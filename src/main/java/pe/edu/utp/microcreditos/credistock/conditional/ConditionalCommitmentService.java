package pe.edu.utp.microcreditos.credistock.conditional;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.*;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import pe.edu.utp.microcreditos.credistock.risk.RiskCapacity;
import pe.edu.utp.microcreditos.credistock.risk.RiskEvaluation;

/** New, opt-in simulation policy; never calls legacy credit acceptance or disbursement. */
@Service
@Transactional
public class ConditionalCommitmentService {
  public static final String POLICY = "CS-CONDITIONAL-SIM-1";
  private final CommercialSupport s;
  private final RiskEvaluation risk;
  private final RiskCapacity capacity;

  public ConditionalCommitmentService(CommercialSupport s, RiskEvaluation risk, RiskCapacity capacity) {
    this.s=s; this.risk=risk; this.capacity=capacity;
  }

  Map<String,Object> scope(Identity i, String commitmentId) {
    s.access.role(i,"ENTIDAD_ADMIN","ANALISTA","AUDITOR","COMERCIO");
    Map<String,Object> c = s.one("select * from cs_conditional_commitment where id=? and entity_id=?",commitmentId,i.entityId());
    if ("COMERCIO".equals(i.role())) {
      var owner=s.commerce(i,(String)c.get("commerce_id"),false).get("owner_account");
      if (!i.accountId().equals(owner) && !s.operator(i,(String)c.get("supplier_id"))) throw SecurityFault.missing();
    }
    require(POLICY.equals(c.get("policy_id")) && "PEN".equals(c.get("currency")),"Política contractual inválida");
    require(CryptoSupport.hash((String)c.get("contract_json")).equals(c.get("contract_hash")),"Contrato alterado");
    verifyEvents(c);
    return c;
  }

  void verifyEvents(Map<String,Object> c) {
    String previous="0".repeat(64);
    long seq=0;
    for(var e:s.db.queryForList("select * from cs_conditional_commitment_event where commitment_id=? order by sequence_no",c.get("id"))) {
      long current=number(e,"sequence_no");
      require(current==++seq && previous.equals(e.get("previous_hash")),"Cadena de compromisos alterada");
      String expected=s.hash(List.of(POLICY,e.get("entity_id"),e.get("commitment_id"),current,
          e.get("kind"),e.get("from_status"),e.get("to_status"),e.get("actor_id"),
          e.get("request_key"),e.get("request_hash"),previous,number(e,"created_at")));
      require(expected.equals(e.get("event_hash")),"Hash de transición de compromiso inválido");
      previous=expected;
    }
    require(seq==number(c,"version"),"Versión del compromiso no coincide con sus eventos");
  }

  Map<String,Object> locked(Identity i,String id) {
    scope(i,id);
    return s.one("select * from cs_conditional_commitment where id=? and entity_id=? for update",id,i.entityId());
  }

  public Map<String,Object> get(String id) {
    Identity i=s.access.current();
    return s.lower(scope(i,id));
  }

  public List<Map<String,Object>> list() {
    Identity i=s.access.current();
    s.access.role(i,"ENTIDAD_ADMIN","ANALISTA","AUDITOR","COMERCIO");
    String sql="select c.* from cs_conditional_commitment c join cs_commerce x on x.id=c.commerce_id and x.entity_id=c.entity_id where c.entity_id=?";
    if ("COMERCIO".equals(i.role())) {
      sql+=" and (x.owner_account=? or exists(select 1 from cs_supplier_operator op where op.supplier_id=c.supplier_id and op.entity_id=c.entity_id and op.account_id=? and op.active=true))";
      return s.lower(s.db.queryForList(sql+" order by c.created_at desc limit 200",i.entityId(),i.accountId(),i.accountId()));
    }
    return s.lower(s.db.queryForList(sql+" order by c.created_at desc limit 200",i.entityId()));
  }

  void record(Identity i,Map<String,Object> c,String kind,String next,String key,Object request) {
    String old=(String)c.get("status");
    long seq=number(c,"version")+1;
    List<Map<String,Object>> previous=s.db.queryForList("select event_hash from cs_conditional_commitment_event where commitment_id=? order by sequence_no desc limit 1",c.get("id"));
    String prior=previous.isEmpty()?"0".repeat(64):(String)previous.getFirst().get("event_hash");
    long time=now();
    String eventId=id();
    String hash=s.hash(List.of(POLICY,i.entityId(),c.get("id"),seq,kind,old,next,i.accountId(),key,s.hash(request),prior,time));
    s.db.update("insert into cs_conditional_commitment_event(id,entity_id,commitment_id,sequence_no,kind,from_status,to_status,actor_id,request_key,request_hash,previous_hash,event_hash,created_at) values(?,?,?,?,?,?,?,?,?,?,?,?,?)",
        eventId,i.entityId(),c.get("id"),seq,kind,old,next,i.accountId(),key,s.hash(request),prior,hash,time);
    int updated=s.db.update("update cs_conditional_commitment set status=?,version=? where id=? and entity_id=? and version=?",next,seq,c.get("id"),i.entityId(),number(c,"version"));
    require(updated==1,"Compromiso modificado concurrentemente");
    s.audit.append(i.entityId(),i.accountId(),"CONDITIONAL_"+kind,(String)c.get("id"));
  }

  public Map<String,Object> propose(ConditionalRequests.Propose command) {
    Identity i=s.access.current();
    s.access.role(i,"ENTIDAD_ADMIN","ANALISTA");
    String commandHash=s.hash(command);
    var prior=s.db.queryForList("select * from cs_conditional_commitment where entity_id=? and request_key=?",i.entityId(),command.requestKey());
    if (!prior.isEmpty()) {
      require(commandHash.equals(prior.getFirst().get("request_hash")),"Clave de propuesta reutilizada con otros datos");
      return get((String)prior.getFirst().get("id"));
    }
    var basis=risk.offerBasis(command.evaluationId());
    var reservation=s.one("select * from cs_risk_reservation where evaluation_id=? and entity_id=? for update",command.evaluationId(),i.entityId());
    require("RESERVADA".equals(reservation.get("status")) && number(reservation,"expires_at")>now(),"No existe reserva vigente");
    require(s.db.queryForObject("select count(*) from cs_credit_offer where reservation_id=?",Integer.class,reservation.get("id"))==0,"La reserva ya tiene una oferta del flujo antiguo");
    var concurrent=s.db.queryForList("select * from cs_conditional_commitment where entity_id=? and request_key=?",i.entityId(),command.requestKey());
    if (!concurrent.isEmpty()) {
      require(commandHash.equals(concurrent.getFirst().get("request_hash")),"Clave de propuesta reutilizada con otros datos");
      return get((String)concurrent.getFirst().get("id"));
    }
    require(s.db.queryForObject("select count(*) from cs_conditional_commitment where reservation_id=?",Integer.class,reservation.get("id"))==0,"La reserva ya tiene compromiso");
    var order=s.one("select * from cs_commercial_order where id=? and entity_id=? for update",basis.orderId(),i.entityId());
    var rev=s.one("select * from cs_order_revision where order_id=? and revision=? and entity_id=?",basis.orderId(),number(order,"current_revision"),i.entityId());
    require(rev.get("confirmed_at")!=null,"El pedido debe estar confirmado");
    require(basis.schedule().terms().upfrontCost().signum()==0
        && basis.schedule().terms().installmentCost().signum()==0,"El piloto de tramos no admite cargos anticipados ni por cuota");
    String id=id();
    BigDecimal cap=decimal(reservation,"amount");
    // Prototype policy: the institutional authorization must happen before the original
    // short B06 reservation expiry; afterwards the authorized goods-delivery window is seven days.
    long reservationDeadline=number(reservation,"expires_at");
    long expiry=now()+7L*24*60*60*1000;
    Map<String,Object> terms=new LinkedHashMap<>();
    terms.put("policy",POLICY); terms.put("mode","SIMULACION"); terms.put("evaluationId",command.evaluationId());
    terms.put("reservationId",reservation.get("id"));terms.put("orderId",order.get("id"));terms.put("orderRevision",order.get("current_revision"));
    terms.put("commerceId",basis.commerceId());terms.put("supplierId",order.get("supplier_id"));
    terms.put("accountId",basis.accountId());terms.put("accountDigest",basis.accountDigest());terms.put("businessFingerprint",basis.fingerprint());
    terms.put("approvedCap",cap);terms.put("currency","PEN");terms.put("schedule",basis.schedule());
    terms.put("orderSnapshot",rev.get("snapshot_json"));terms.put("expiresAt",expiry);
    terms.put("reservationAuthorizeBy",reservationDeadline);terms.put("deliveryWindowDays",7);
    terms.put("trancheSchedulePolicy",ConditionalTrancheCreditService.SCHEDULE_POLICY);
    terms.put("allocationPolicy",ConditionalTrancheMath.POLICY);
    terms.put("rule","ACEPTACION_COMERCIAL_NO_ES_DEUDA; SOLO_CONFIRMACION_BANCARIA_POR_TRAMO_ACTIVA_PRINCIPAL");
    String json=s.encode(terms);
    s.db.update("insert into cs_conditional_commitment(id,entity_id,evaluation_id,reservation_id,order_id,order_revision,commerce_id,supplier_id,policy_id,currency,approved_cap,contract_json,contract_hash,status,expires_at,version,request_key,request_hash,created_by,created_at) values(?,?,?,?,?,?,?,?,?,?,?,?,?,'PROPUESTO',?,0,?,?,?,?)",
        id,i.entityId(),command.evaluationId(),reservation.get("id"),order.get("id"),order.get("current_revision"),basis.commerceId(),order.get("supplier_id"),POLICY,"PEN",cap,json,CryptoSupport.hash(json),expiry,command.requestKey(),commandHash,i.accountId(),now());
    s.audit.append(i.entityId(),i.accountId(),"CONDITIONAL_PROPOSED",id);
    return get(id);
  }

  public Map<String,Object> accept(String id,ConditionalRequests.Accept request) {
    Identity i=s.access.current(); s.access.role(i,"COMERCIO");
    var c=locked(i,id);
    if ("ACEPTADO".equals(c.get("status"))) {
      var old=s.db.queryForList("select request_hash from cs_conditional_commitment_event where commitment_id=? and request_key=?",id,request.requestKey());
      if (!old.isEmpty() && old.getFirst().get("request_hash").equals(s.hash(request))) return get(id);
    }
    require(i.accountId().equals(s.commerce(i,(String)c.get("commerce_id"),false).get("owner_account")),"Solo el titular acepta");
    version(c,request.expectedVersion());
    require("PROPUESTO".equals(c.get("status")) && number(c,"expires_at")>now(),"Oferta condicionada vencida o ya aceptada");
    require(request.accepted() && request.contractHash().equals(c.get("contract_hash")),"Confirme el contrato exacto");
    record(i,c,"ACCEPT","ACEPTADO",request.requestKey(),request);
    return get(id);
  }

  public Map<String,Object> authorize(String id,ConditionalRequests.Command request) {
    Identity i=s.access.current(); s.access.role(i,"ENTIDAD_ADMIN"); s.access.strong(i);
    var read=scope(i,id);
    var reservationRef=s.one("select line_id from cs_risk_reservation where id=? and entity_id=?",read.get("reservation_id"),i.entityId());
    capacity.lock(i,(String)reservationRef.get("line_id")); // consistent line/pool -> reservation/commitment ordering
    var c=locked(i,id);
    if ("VIGENTE".equals(c.get("status"))) {
      var old=s.db.queryForList("select request_hash from cs_conditional_commitment_event where commitment_id=? and request_key=?",id,request.requestKey());
      if (!old.isEmpty() && old.getFirst().get("request_hash").equals(s.hash(request))) return get(id);
    }
    version(c,request.expectedVersion());
    require("ACEPTADO".equals(c.get("status")) && number(c,"expires_at")>now(),"Compromiso no aceptado o vencido");
    var reservation=s.one("select * from cs_risk_reservation where id=? and entity_id=? for update",c.get("reservation_id"),i.entityId());
    require(reservation.get("evaluation_id").equals(c.get("evaluation_id")),"Reserva y evaluación del compromiso no coinciden");
    require("RESERVADA".equals(reservation.get("status")) && number(reservation,"expires_at")>now(),"Reserva financiera no disponible");
    var basis=risk.offerBasis((String)c.get("evaluation_id"));
    var terms=s.json.readTree((String)c.get("contract_json"));
    require(basis.fingerprint().equals(terms.path("businessFingerprint").asString())
        && basis.accountDigest().equals(terms.path("accountDigest").asString()),"Cambió el pedido o cuenta: se necesita nueva autorización");
    require(s.db.queryForObject("select count(*) from cs_credit_offer where reservation_id=?",Integer.class,c.get("reservation_id"))==0,"La reserva ya tiene una oferta histórica");
    // Leave risk reservation RESERVADA and counting toward available capacity until M4/M6 reconciliation.
    // No credit, outbox, due date or principal is created here.
    record(i,c,"AUTHORIZE","VIGENTE",request.requestKey(),request);
    return get(id);
  }
  /** Release ONLY an entirely unfunded commitment. Partial financing remains M4-M6. */
  private Map<String,Object> terminate(String id,ConditionalRequests.Command request,boolean expiry) {
    Identity i=s.access.current();s.access.role(i,"ENTIDAD_ADMIN");s.access.strong(i);
    var read=scope(i,id);
    var reservationRef=s.one("select line_id from cs_risk_reservation where id=? and entity_id=?",read.get("reservation_id"),i.entityId());
    capacity.lock(i,(String)reservationRef.get("line_id"));
    var c=locked(i,id);
    String target=expiry?"VENCIDO":"CANCELADO_SIN_DESEMBOLSO";
    if(target.equals(c.get("status"))) {
      var events=s.db.queryForList("select request_hash from cs_conditional_commitment_event where commitment_id=? and request_key=?",id,request.requestKey());
      if (!events.isEmpty() && events.getFirst().get("request_hash").equals(s.hash(request))) return get(id);
    }
    version(c,request.expectedVersion());
    require(Set.of("PROPUESTO","ACEPTADO","VIGENTE").contains(c.get("status")),"No se puede cancelar esta etapa del compromiso");
    require(!expiry || number(c,"expires_at")<=now(),"El compromiso todavía está vigente");
    require(s.db.queryForObject("select count(*) from cs_conditional_disbursement_tranche where commitment_id=?",Integer.class,id)==0,"No se cancela un compromiso con tramos registrados");
    require(s.db.queryForObject("select count(*) from cs_conditional_funding_allocation where commitment_id=?",Integer.class,id)==0,"Existen bienes asignados a financiación");
    require(s.db.queryForObject("select count(*) from cs_conditional_goods_event e join cs_conditional_goods_case g on g.id=e.case_id where g.commitment_id=?",Integer.class,id)==0,"Existe actividad de entrega que requiere resolución comercial");
    var original=s.one("select * from cs_risk_reservation where id=? and entity_id=?",c.get("reservation_id"),i.entityId());
    capacity.lock(i,(String)original.get("line_id"));
    var reservation=s.one("select * from cs_risk_reservation where id=? and entity_id=? for update",c.get("reservation_id"),i.entityId());
    require("RESERVADA".equals(reservation.get("status")) || "EXPIRADA".equals(reservation.get("status")),"Reserva modificada: requiere conciliación");
    if("RESERVADA".equals(reservation.get("status"))) {
      String destination=expiry?"EXPIRADA":"LIBERADA";
      String exposureKey="conditional-"+id+"-"+destination;
      s.db.update("update cs_risk_reservation set status=?,version=version+1 where id=? and entity_id=?",destination,c.get("reservation_id"),i.entityId());
      s.db.update("insert into cs_risk_reservation_event(id,entity_id,reservation_id,from_status,to_status,evidence_ref,request_key,request_hash,actor_id,created_at) values(?,?,?,?,?,?,?,?,?,?)",
          id(),i.entityId(),c.get("reservation_id"),"RESERVADA",destination,"SIM-CONDITIONAL-END",exposureKey,s.hash(List.of(id,request)),i.accountId(),now());
    }
    record(i,c,expiry?"EXPIRE":"CANCEL",target,request.requestKey(),request);
    s.db.update("update cs_conditional_goods_case set status='CANCELADO' where commitment_id=? and status='ABIERTO'",id);
    return get(id);
  }

  public Map<String,Object> expire(String id,ConditionalRequests.Command request) {
    return terminate(id,request,true);
  }

  public Map<String,Object> cancelUnfundedRemainder(String id,ConditionalRequests.Command request) {
    return terminate(id,request,false);
  }

  /** M6: release ONLY the unfunded part; confirmed tranche credit remains live. */
  public Map<String,Object> closeUnfundedRemainder(String id,ConditionalRequests.Command cmd) {
    Identity i=s.access.current();s.access.role(i,"ENTIDAD_ADMIN");s.access.strong(i);
    var first=scope(i,id);
    var r=s.one("select line_id from cs_risk_reservation where id=? and entity_id=?",first.get("reservation_id"),i.entityId());
    capacity.lock(i,(String)r.get("line_id"));
    var c=locked(i,id);
    var prior=s.db.queryForList("select request_hash from cs_conditional_commitment_event where commitment_id=? and request_key=?",id,cmd.requestKey());
    if (!prior.isEmpty()) {
      require(prior.getFirst().get("request_hash").equals(s.hash(cmd)),"Clave de cierre reutilizada");
      return get(id);
    }
    version(c,cmd.expectedVersion());
    require(Set.of("PARCIALMENTE_DESEMBOLSADO","TOTALMENTE_DESEMBOLSADO","VIGENTE").contains(c.get("status")),"Compromiso no permite cierre del remanente");
    require(s.db.queryForObject("select count(*) from cs_conditional_disbursement_tranche where commitment_id=? and status in ('ASIGNADO','AUTORIZADO','LISTO','EN_PROCESO','INCIERTO','DISCREPANCIA')",Long.class,id)==0,"Hay tramos pendientes o inciertos; no liberar cupo");
    BigDecimal confirmed=s.db.queryForObject("select coalesce(sum(amount),0) from cs_conditional_disbursement_tranche where commitment_id=? and status='CONFIRMADO'",BigDecimal.class,id);
    require(confirmed.signum()>0,"Use la cancelación original si no hubo desembolsos");
    BigDecimal released=s.db.queryForObject("select coalesce(sum(amount),0) from cs_conditional_exposure_event where commitment_id=? and kind='LIBERADO'",BigDecimal.class,id);
    BigDecimal remainder=decimal(c,"approved_cap").subtract(confirmed).subtract(released);
    require(remainder.signum()>=0,"Exposición del compromiso inconsistente");
    if(remainder.signum()>0)
      s.db.update("insert into cs_conditional_exposure_event(id,entity_id,commitment_id,tranche_id,kind,amount,request_key,request_hash,created_at) values(?,?,?,null,'LIBERADO',?,?,?,?)",
          id(),i.entityId(),id,remainder,cmd.requestKey(),s.hash(cmd),now());
    record(i,c,"CLOSE_UNFUNDED","CERRADO_CON_REMANENTE_LIBERADO",cmd.requestKey(),cmd);
    return get(id);
  }

}
