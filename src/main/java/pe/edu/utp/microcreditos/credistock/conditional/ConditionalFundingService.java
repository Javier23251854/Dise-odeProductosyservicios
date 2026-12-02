package pe.edu.utp.microcreditos.credistock.conditional;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

import java.math.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.*;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import pe.edu.utp.microcreditos.credistock.risk.RiskCapacity;
import pe.edu.utp.microcreditos.credistock.fulfillment.FulfillmentMath;

/** M4: accepted units -> exclusive financing allocations. NO bank or debt mutation. */
@Service
@Transactional
public class ConditionalFundingService {
  private final CommercialSupport s;
  private final ConditionalCommitmentService commitments;
  private final RiskCapacity capacity;
  public ConditionalFundingService(CommercialSupport s, ConditionalCommitmentService commitments, RiskCapacity capacity) {
    this.s=s; this.commitments=commitments; this.capacity=capacity;
  }

  public Map<String,Object> allocate(String commitmentId,ConditionalRequests.Allocate cmd) {
    Identity i=s.access.current();s.access.role(i,"ENTIDAD_ADMIN","ANALISTA");
    // Always lock line/pool before commitment, matching risk authorization and M5.
    var inspected=commitments.scope(i,commitmentId);
    var ref=s.one("select line_id from cs_risk_reservation where id=? and entity_id=?",inspected.get("reservation_id"),i.entityId());
    capacity.lock(i,(String)ref.get("line_id"));
    // The commitment row is the common serialization point for ALL allocation and bank events.
    var c=commitments.locked(i,commitmentId);
    var old=s.db.queryForList("select * from cs_conditional_funding_allocation where commitment_id=? and request_key=?",commitmentId,cmd.requestKey());
    String requestHash=s.hash(cmd);
    if (!old.isEmpty()) {
      require(requestHash.equals(old.getFirst().get("request_hash")),"Clave reutilizada con otra asignacion");
      return trancheByAllocation(i,(String)old.getFirst().get("id"));
    }
    version(c,cmd.expectedVersion());
    require(Set.of("VIGENTE","PARCIALMENTE_DESEMBOLSADO").contains(c.get("status")) && number(c,"expires_at")>now(),"Compromiso no vigente");
    var reservation=s.one("select * from cs_risk_reservation where id=? and entity_id=? for update",c.get("reservation_id"),i.entityId());
    require("RESERVADA".equals(reservation.get("status")),"Reserva financiera ya no disponible");
    var acceptance=s.one("select * from cs_conditional_goods_event where id=? and commitment_id=? and entity_id=? and kind='ACEPTACION'",cmd.acceptanceEventId(),commitmentId,i.entityId());
    var g=s.one("select * from cs_conditional_goods_case where id=? and commitment_id=? and entity_id=?",acceptance.get("case_id"),commitmentId,i.entityId());
    require(!Set.of("DISPUTA","CANCELADO").contains(g.get("status")),"Expediente comercial bloqueado");
    var line=s.one("select * from cs_conditional_goods_line where case_id=? and line_no=? and entity_id=?",g.get("id"),acceptance.get("line_no"),i.entityId());
    BigDecimal qty=cmd.quantity().setScale(3,RoundingMode.UNNECESSARY);
    require(qty.signum()>0 && ( !"NIU".equals(line.get("base_unit")) || qty.stripTrailingZeros().scale()<=0),"Cantidad invalida para la unidad");
    BigDecimal acceptedBefore=s.db.queryForObject("select coalesce(sum(quantity),0) from cs_conditional_goods_event where case_id=? and line_no=? and kind='ACEPTACION' and sequence_no<?",BigDecimal.class,g.get("id"),acceptance.get("line_no"),acceptance.get("sequence_no"));
    BigDecimal eventQty=decimal(acceptance,"quantity");
    // Freeze the authorized principal across all eligible order lines. This accounts for
    // borrower contributions and cap reductions BEFORE prorating accepted units.
    var weights=new ArrayList<FulfillmentMath.Weight>();
    for(var candidate:s.db.queryForList("select line_no,eligible_total from cs_conditional_goods_line where case_id=? and entity_id=? order by line_no",g.get("id"),i.entityId()))
      weights.add(new FulfillmentMath.Weight(((Number)candidate.get("line_no")).intValue(),decimal(candidate,"eligible_total")));
    var lineCaps=FulfillmentMath.allocate(decimal(c,"approved_cap"),weights);
    BigDecimal lineCap=lineCaps.get(((Number)line.get("line_no")).intValue());
    require(lineCap!=null,"Línea de financiación fuera del compromiso");
    BigDecimal eventAmount=ConditionalTrancheMath.eventValue(lineCap,decimal(line,"ordered_base"),acceptedBefore,eventQty);
    var used=s.one("select coalesce(sum(quantity),0) as qty,coalesce(sum(amount),0) as amount from cs_conditional_funding_allocation where goods_event_id=? and status in ('RESERVADA','CONFIRMADA')",acceptance.get("id"));
    BigDecimal amount=ConditionalTrancheMath.allocate(eventAmount,eventQty,decimal(used,"qty"),qty);
    BigDecimal assigned=s.db.queryForObject("select coalesce(sum(amount),0) from cs_conditional_funding_allocation where commitment_id=? and status in ('RESERVADA','CONFIRMADA')",BigDecimal.class,commitmentId);
    require(assigned.add(amount).compareTo(decimal(c,"approved_cap"))<=0,"Supera el tope autorizado del compromiso");
    String allocation=id(),tranche=id(),instruction="SIM-TRANCHE-"+tranche;
    s.db.update("insert into cs_conditional_funding_allocation(id,entity_id,commitment_id,goods_event_id,quantity,amount,status,request_key,request_hash,created_at) values(?,?,?,?,?,?,'RESERVADA',?,?,?)",allocation,i.entityId(),commitmentId,acceptance.get("id"),qty,amount,cmd.requestKey(),requestHash,now());
    var terms=s.json.readTree((String)c.get("contract_json"));
    String digest=terms.path("accountDigest").asString();
    require(!digest.isBlank(),"Cuenta del proveedor sin huella contractual");
    s.db.update("insert into cs_conditional_disbursement_tranche(id,entity_id,commitment_id,allocation_id,amount,status,instruction_key,account_hash,version,created_at) values(?,?,?,?,?,'ASIGNADO',?,?,0,?)",tranche,i.entityId(),commitmentId,allocation,amount,instruction,digest,now());
    // An allocation is not capital. Persist only an exclusive reservation of accepted goods.
    commitments.record(i,c,"ALLOCATE",(String)c.get("status"),cmd.requestKey(),cmd);
    s.audit.append(i.entityId(),i.accountId(),"CONDITIONAL_ALLOCATED",tranche);
    return trancheByAllocation(i,allocation);
  }

  Map<String,Object> trancheByAllocation(Identity i,String allocation) {
    return s.lower(s.one("select t.* from cs_conditional_disbursement_tranche t where t.allocation_id=? and t.entity_id=?",allocation,i.entityId()));
  }

  public Map<String,Object> tranche(String id) {
    Identity i=s.access.current();s.access.role(i,"ENTIDAD_ADMIN","ANALISTA","AUDITOR","COMERCIO");
    var t=s.one("select * from cs_conditional_disbursement_tranche where id=? and entity_id=?",id,i.entityId());
    commitments.scope(i,(String)t.get("commitment_id"));
    return s.lower(t);
  }
}
