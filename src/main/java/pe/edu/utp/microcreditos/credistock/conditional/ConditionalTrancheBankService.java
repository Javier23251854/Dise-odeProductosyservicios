package pe.edu.utp.microcreditos.credistock.conditional;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.*;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import pe.edu.utp.microcreditos.credistock.risk.RiskCapacity;

/** M5 simulated-only outbox/inbox; no real-bank invocation. */
@Service
@Transactional
public class ConditionalTrancheBankService {
  private final CommercialSupport s;
  private final ConditionalCommitmentService commitments;
  private final ConditionalTrancheCreditService credits;
  private final RiskCapacity capacity;
  public ConditionalTrancheBankService(CommercialSupport s,ConditionalCommitmentService commitments,
      ConditionalTrancheCreditService credits,RiskCapacity capacity) {
    this.s=s;this.commitments=commitments;this.credits=credits;this.capacity=capacity;
  }

  private Map<String,Object> lockedCommitment(Identity i,String trancheId) {
    var first=s.one("select commitment_id from cs_conditional_disbursement_tranche where id=? and entity_id=?",trancheId,i.entityId());
    var preliminary=commitments.scope(i,(String)first.get("commitment_id"));
    var r=s.one("select line_id from cs_risk_reservation where id=? and entity_id=?",preliminary.get("reservation_id"),i.entityId());
    capacity.lock(i,(String)r.get("line_id"));
    return commitments.locked(i,(String)first.get("commitment_id"));
  }

  private Map<String,Object> lockedTranche(Identity i,String trancheId,String commitmentId) {
    return s.one("select * from cs_conditional_disbursement_tranche where id=? and entity_id=? and commitment_id=? for update",trancheId,i.entityId(),commitmentId);
  }

  private void assertReservation(Identity i,Map<String,Object> c) {
    require(Set.of("VIGENTE","PARCIALMENTE_DESEMBOLSADO").contains(c.get("status")) && number(c,"expires_at")>now(),"Compromiso vencido o no vigente");
    var r=s.one("select * from cs_risk_reservation where id=? and entity_id=? for update",c.get("reservation_id"),i.entityId());
    require("RESERVADA".equals(r.get("status")),"Exposición del compromiso no está reservada");
    var terms=s.json.readTree((String)c.get("contract_json"));
    require(ConditionalTrancheCreditService.SCHEDULE_POLICY.equals(terms.path("trancheSchedulePolicy").asString()),"Condiciones de plazo no versionadas");
    // Protect the frozen payee: if the supplier changed beneficiary account or its data,
    // it is not permissible to send a tranche under the old authorization.
    var supplier=s.supplier(i,(String)c.get("supplier_id"),true);
    String accountId=terms.path("accountId").asString();
    require(accountId.equals(supplier.get("current_account_id")),"El proveedor cambió su cuenta; requiere nueva autorización");
    var bankAccount=s.one("select * from cs_supplier_account where id=? and entity_id=?",accountId,i.entityId());
    require(s.hash(s.lower(bankAccount)).equals(terms.path("accountDigest").asString()),"Los datos bancarios del proveedor cambiaron");
  }

  private void mandate(Identity i,Map<String,Object> t) {
    var m=s.one("select * from cs_risk_mandate where entity_id=? and account_id=? for update",i.entityId(),i.accountId());
    require(!today().isAfter(((java.sql.Date)m.get("valid_until")).toLocalDate())
        && decimal(m,"ceiling").compareTo(decimal(t,"amount"))>=0,"Mandato institucional vencido o insuficiente");
  }

  /** Institutional authorization, independent of the commercial acceptance. */
  public Map<String,Object> authorize(String trancheId,ConditionalRequests.TrancheCommand cmd) {
    Identity i=s.access.current();s.access.role(i,"ENTIDAD_ADMIN");s.access.strong(i);
    var c=lockedCommitment(i,trancheId);
    var t=lockedTranche(i,trancheId,(String)c.get("id"));
    String digest=s.hash(List.of(cmd,t.get("id"),t.get("amount"),t.get("account_hash"),c.get("contract_hash"),i.accountId()));
    if("AUTORIZADO".equals(t.get("status")) && digest.equals(t.get("authorization_hash"))) return s.lower(t);
    version(t,cmd.expectedVersion());
    assertReservation(i,c);
    require("ASIGNADO".equals(t.get("status")),"El tramo no está asignado o ya fue enviado");
    mandate(i,t);
    require(s.db.update("update cs_conditional_disbursement_tranche set status='AUTORIZADO',authorization_hash=?,version=version+1 where id=? and entity_id=? and version=?",digest,trancheId,i.entityId(),cmd.expectedVersion())==1,"Autorización concurrente");
    commitments.record(i,c,"TRANCHE_AUTHORIZE",(String)c.get("status"),cmd.requestKey(),cmd);
    s.audit.append(i.entityId(),i.accountId(),"CONDITIONAL_TRANCHE_AUTHORIZED",trancheId);
    return s.lower(lockedTranche(i,trancheId,(String)c.get("id")));
  }

  /** Durable dispatch creates one simulated PENDIENTE operation; no principal or schedule. */
  public Map<String,Object> dispatch(String trancheId,ConditionalRequests.TrancheCommand cmd) {
    Identity i=s.access.current();s.access.role(i,"ENTIDAD_ADMIN");s.access.strong(i);
    var c=lockedCommitment(i,trancheId);
    var t=lockedTranche(i,trancheId,(String)c.get("id"));
    var existing=s.db.queryForList("select * from cs_conditional_tranche_outbox where tranche_id=? and entity_id=?",trancheId,i.entityId());
    if (!existing.isEmpty()) {
      require(existing.getFirst().get("payload_hash").equals(payloadHash(c,t)),"No coincide la instrucción ya enviada");
      return s.lower(existing.getFirst());
    }
    version(t,cmd.expectedVersion());assertReservation(i,c);
    mandate(i,t);
    require("AUTORIZADO".equals(t.get("status")) && t.get("authorization_hash")!=null,"Tramo no autorizado");
    String json=payload(c,t), hash=CryptoSupport.hash(json), outboxId=id(), ref="SIMBANK-"+trancheId;
    s.db.update("insert into cs_conditional_tranche_outbox(id,entity_id,tranche_id,instruction_key,payload_json,payload_hash,status,attempts,lease_until,version,external_ref) values(?,?,?,?,?,?,'EN_PROCESO',1,0,0,?)",
        outboxId,i.entityId(),trancheId,t.get("instruction_key"),json,hash,ref);
    s.db.update("insert into cs_conditional_sim_bank_operation(instruction_key,entity_id,payload_json,payload_hash,external_ref,status,version) values(?,?,?,?,?,'PENDIENTE',0)",t.get("instruction_key"),i.entityId(),json,hash,ref);
    require(s.db.update("update cs_conditional_disbursement_tranche set status='EN_PROCESO',version=version+1 where id=? and entity_id=? and version=?",trancheId,i.entityId(),cmd.expectedVersion())==1,"Envío concurrente");
    commitments.record(i,c,"TRANCHE_SEND",(String)c.get("status"),cmd.requestKey(),cmd);
    s.audit.append(i.entityId(),i.accountId(),"CONDITIONAL_TRANCHE_SENT_SIMULATED",trancheId);
    return s.lower(s.one("select * from cs_conditional_tranche_outbox where id=? and entity_id=?",outboxId,i.entityId()));
  }

  private String payload(Map<String,Object> c,Map<String,Object> t) {
    Map<String,Object> body=new LinkedHashMap<>();
    body.put("policy","CS-CONDITIONAL-BANK-SIM-1");body.put("commitmentId",c.get("id"));
    body.put("contractHash",c.get("contract_hash"));body.put("trancheId",t.get("id"));
    body.put("instructionKey",t.get("instruction_key"));body.put("amount",t.get("amount"));
    body.put("currency","PEN");body.put("accountHash",t.get("account_hash"));
    body.put("authorizationHash",t.get("authorization_hash"));
    return s.encode(body);
  }
  private String payloadHash(Map<String,Object> c,Map<String,Object> t) {return CryptoSupport.hash(payload(c,t));}

  /** A tranche not sent to the simulator can be canceled and its accepted goods reused. */
  public Map<String,Object> cancelBeforeSend(String trancheId,ConditionalRequests.TrancheCommand cmd) {
    Identity i=s.access.current();s.access.role(i,"ENTIDAD_ADMIN");s.access.strong(i);
    var c=lockedCommitment(i,trancheId);
    var t=lockedTranche(i,trancheId,(String)c.get("id"));
    if("CANCELADO_ANTES_ENVIO".equals(t.get("status"))) {
      var previous=s.db.queryForList("select request_hash from cs_conditional_commitment_event where commitment_id=? and kind='TRANCHE_CANCEL' and request_key=?",c.get("id"),cmd.requestKey());
      require(!previous.isEmpty() && previous.getFirst().get("request_hash").equals(s.hash(cmd)),"Cancelación anterior no coincide");
      return s.lower(t);
    }
    version(t,cmd.expectedVersion());
    require(Set.of("ASIGNADO","AUTORIZADO").contains(t.get("status")),"El tramo enviado no se puede cancelar sin conciliación");
    require(s.db.queryForObject("select count(*) from cs_conditional_tranche_outbox where tranche_id=?",Long.class,trancheId)==0,"El tramo ya tiene instrucción bancaria");
    s.db.update("update cs_conditional_disbursement_tranche set status='CANCELADO_ANTES_ENVIO',version=version+1 where id=?",trancheId);
    s.db.update("update cs_conditional_funding_allocation set status='LIBERADA' where id=? and status='RESERVADA'",t.get("allocation_id"));
    commitments.record(i,c,"TRANCHE_CANCEL",(String)c.get("status"),cmd.requestKey(),cmd);
    return s.lower(s.one("select * from cs_conditional_disbursement_tranche where id=? and entity_id=?",trancheId,i.entityId()));
  }

  /** Simulated bank event. CONFIRMADO and obligation are committed atomically. */
  public Map<String,Object> receive(String trancheId,ConditionalRequests.SimulatedBankReceipt receipt) {
    Identity i=s.access.current();s.access.role(i,"ENTIDAD_ADMIN");s.access.strong(i);
    require(receipt.eventId()!=null && receipt.eventId().matches("SIM-[A-Za-z0-9_-]{8,75}"),"Evento bancario sintético inválido");
    var c=lockedCommitment(i,trancheId);
    var t=lockedTranche(i,trancheId,(String)c.get("id"));
    var o=s.one("select * from cs_conditional_tranche_outbox where tranche_id=? and entity_id=? for update",trancheId,i.entityId());
    var bank=s.one("select * from cs_conditional_sim_bank_operation where instruction_key=? and entity_id=? for update",t.get("instruction_key"),i.entityId());
    String reqHash=s.hash(receipt);
    var previous=s.db.queryForList("select receipt_hash from cs_conditional_tranche_inbox where entity_id=? and event_id=?",i.entityId(),receipt.eventId());
    if (!previous.isEmpty()) {
      require(reqHash.equals(previous.getFirst().get("receipt_hash")),"Evento bancario repetido con otros datos");
      return s.lower(t);
    }
    require(receipt.externalRef().equals(bank.get("external_ref")) && receipt.externalRef().equals(o.get("external_ref")),"Referencia de banco no coincide");
    require(CryptoSupport.hash((String)o.get("payload_json")).equals(o.get("payload_hash"))
        && o.get("payload_hash").equals(bank.get("payload_hash"))
        && o.get("payload_hash").equals(payloadHash(c,t)),"Instrucción bancaria alterada");
    s.db.update("insert into cs_conditional_tranche_inbox(entity_id,event_id,outbox_id,receipt_json,receipt_hash,received_at) values(?,?,?,?,?,?)",i.entityId(),receipt.eventId(),o.get("id"),s.encode(receipt),reqHash,now());
    String old=(String)bank.get("status");
    String next=receipt.outcome().name();
    // An out-of-order PENDIENTE is only audit evidence, NEVER a new terminal outcome.
    if(!"PENDIENTE".equals(old) && "PENDIENTE".equals(next)) return s.lower(t);
    if(!"PENDIENTE".equals(old) && !old.equals(next)) {
      // Contradictory result is quarantined; any previously created principal remains untouched.
      s.db.update("update cs_conditional_disbursement_tranche set status='DISCREPANCIA',version=version+1 where id=? and entity_id=?",trancheId,i.entityId());
      s.db.update("update cs_conditional_tranche_outbox set status='DISCREPANCIA',version=version+1 where id=? and entity_id=?",o.get("id"),i.entityId());
      commitments.record(i,c,"BANK_DISCREPANCY","BLOQUEADO_POR_DISCREPANCIA",receipt.eventId(),receipt);
      return s.lower(s.one("select * from cs_conditional_disbursement_tranche where id=? and entity_id=?",trancheId,i.entityId()));
    }
    if("PENDIENTE".equals(next)) {
      if(!Set.of("CONFIRMADO","RECHAZADO","DISCREPANCIA").contains(t.get("status"))) {
        s.db.update("update cs_conditional_disbursement_tranche set status='INCIERTO',version=version+1 where id=?",trancheId);
        s.db.update("update cs_conditional_tranche_outbox set status='INCIERTO',version=version+1 where id=?",o.get("id"));
      }
    } else if("CONFIRMADO".equals(next) && !"CONFIRMADO".equals(old)) {
      require(Set.of("EN_PROCESO","INCIERTO").contains(t.get("status")),"Tramo bloqueado para confirmación");
      credits.confirm(i,c,t); // if schedule fails the whole result rolls back
      s.db.update("update cs_conditional_disbursement_tranche set status='CONFIRMADO',external_ref=?,version=version+1 where id=?",receipt.externalRef(),trancheId);
      s.db.update("update cs_conditional_tranche_outbox set status='CONFIRMADO',version=version+1 where id=?",o.get("id"));
      s.db.update("update cs_conditional_funding_allocation set status='CONFIRMADA' where id=? and status='RESERVADA'",t.get("allocation_id"));
      BigDecimal done=s.db.queryForObject("select coalesce(sum(amount),0) from cs_conditional_disbursement_tranche where commitment_id=? and status='CONFIRMADO'",BigDecimal.class,c.get("id"));
      String state=done.compareTo(decimal(c,"approved_cap"))>=0?"TOTALMENTE_DESEMBOLSADO":"PARCIALMENTE_DESEMBOLSADO";
      commitments.record(i,c,"BANK_CONFIRMED",state,receipt.eventId(),receipt);
    } else if("RECHAZADO".equals(next) && !"RECHAZADO".equals(old)) {
      require(Set.of("EN_PROCESO","INCIERTO").contains(t.get("status")),"Tramo bloqueado para rechazo");
      s.db.update("update cs_conditional_disbursement_tranche set status='RECHAZADO',version=version+1 where id=?",trancheId);
      s.db.update("update cs_conditional_tranche_outbox set status='RECHAZADO',version=version+1 where id=?",o.get("id"));
      s.db.update("update cs_conditional_funding_allocation set status='LIBERADA' where id=? and status='RESERVADA'",t.get("allocation_id"));
      commitments.record(i,c,"BANK_REJECTED",(String)c.get("status"),receipt.eventId(),receipt);
    }
    if(!"PENDIENTE".equals(next) && "PENDIENTE".equals(old))
      s.db.update("update cs_conditional_sim_bank_operation set status=?,version=version+1 where instruction_key=? and entity_id=?",next,t.get("instruction_key"),i.entityId());
    s.audit.append(i.entityId(),i.accountId(),"CONDITIONAL_BANK_RECEIPT_SIMULATED",trancheId);
    return s.lower(s.one("select * from cs_conditional_disbursement_tranche where id=? and entity_id=?",trancheId,i.entityId()));
  }
}
