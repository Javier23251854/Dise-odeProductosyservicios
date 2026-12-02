package pe.edu.utp.microcreditos.credistock.conditional;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.Identity;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;

/** M7: read model with scoped, non-sensitive views; no banking or credit mutation. */
@Service
@Transactional
public class ConditionalReadService {
  private final CommercialSupport s;
  private final ConditionalCommitmentService commitments;
  private final ConditionalGoodsService goods;
  public ConditionalReadService(CommercialSupport s, ConditionalCommitmentService commitments,
      ConditionalGoodsService goods) {
    this.s=s; this.commitments=commitments; this.goods=goods;
  }

  public List<Map<String,Object>> list() {
    var rows=commitments.list();
    var result=new ArrayList<Map<String,Object>>();
    for(var row:rows) result.add(summary((String)row.get("id")));
    return result;
  }

  public Map<String,Object> summary(String id) {
    Identity i=s.access.current();
    var c=commitments.scope(i,id);
    BigDecimal cap=decimal(c,"approved_cap");
    // Confirmed capital remains recognised even when a bank later reports DISCREPANCIA.
    BigDecimal confirmed=s.db.queryForObject(
        "select coalesce(sum(cr.principal),0) from cs_conditional_tranche_credit cr "
        +"join cs_conditional_disbursement_tranche t on t.id=cr.tranche_id "
        +"where t.commitment_id=? and cr.entity_id=?",BigDecimal.class,id,i.entityId());
    BigDecimal allocated=s.db.queryForObject(
        "select coalesce(sum(a.amount),0) from cs_conditional_funding_allocation a "
        +"where a.commitment_id=? and a.entity_id=? and a.status='RESERVADA'",BigDecimal.class,id,i.entityId());
    BigDecimal released=s.db.queryForObject(
        "select coalesce(sum(amount),0) from cs_conditional_exposure_event "
        +"where commitment_id=? and entity_id=? and kind='LIBERADO' and tranche_id is null",BigDecimal.class,id,i.entityId());
    BigDecimal refunded=s.db.queryForObject(
        "select coalesce(sum(amount),0) from cs_conditional_exposure_event "
        +"where commitment_id=? and entity_id=? and kind='LIBERADO' and tranche_id is not null",BigDecimal.class,id,i.entityId());
    // Cupo is NOT eligible delivered goods. Always show it separately from allocation.
    BigDecimal remaining=cap.subtract(confirmed).subtract(allocated).subtract(released);
    require(remaining.signum()>=0,"Cupo comprometido inconsistente");
    var goods=s.db.queryForList("select id,status,version from cs_conditional_goods_case where commitment_id=? and entity_id=? order by created_at",id,i.entityId());
    var tranches=s.db.queryForList(
        "select t.id,t.amount,t.status,t.version,t.external_ref,cr.id as credit_id "
        +"from cs_conditional_disbursement_tranche t left join cs_conditional_tranche_credit cr "
        +"on cr.tranche_id=t.id and cr.entity_id=t.entity_id "
        +"where t.commitment_id=? and t.entity_id=? order by t.created_at,t.id",id,i.entityId());
    var result=new LinkedHashMap<String,Object>();
    result.put("id",id);result.put("flowPolicy",ConditionalCommitmentService.POLICY);
    result.put("status",c.get("status"));result.put("version",number(c,"version"));
    result.put("currency",c.get("currency"));result.put("approvedCap",cap);
    result.put("fundedConfirmed",confirmed);result.put("allocatedPending",allocated);
    result.put("released",released);result.put("refunded",refunded);
    result.put("liveDebt",confirmed.subtract(refunded));
    result.put("undisbursedAvailable",remaining);
    result.put("expiresAt",number(c,"expires_at"));result.put("contractHash",c.get("contract_hash"));
    result.put("goodsCases",s.lower(goods));result.put("tranches",s.lower(tranches));
    result.put("simulation",true);
    // Suppliers can track their deliveries/payment states, not the borrower's credit evaluation.
    boolean supplierOperator="COMERCIO".equals(i.role())
        && s.operator(i,(String)c.get("supplier_id"))
        && !i.accountId().equals(s.commerce(i,(String)c.get("commerce_id"),false).get("owner_account"));
    result.put("supplierView",supplierOperator);
    if(!supplierOperator) {
      var contract=s.json.readTree((String)c.get("contract_json"));
      var preview=new LinkedHashMap<String,Object>();
      preview.put("orderId",contract.path("orderId").asString());
      preview.put("orderRevision",contract.path("orderRevision"));
      preview.put("supplierId",contract.path("supplierId").asString());
      preview.put("currency",contract.path("currency").asString());
      preview.put("approvedCap",cap);
      preview.put("schedule",contract.path("schedule"));
      preview.put("deliveryWindowDays",contract.path("deliveryWindowDays"));
      preview.put("trancheSchedulePolicy",contract.path("trancheSchedulePolicy").asString());
      result.put("contractPreview",preview);
      result.put("evaluationId",c.get("evaluation_id"));
      result.put("commerceId",c.get("commerce_id"));
      result.put("reservationId",c.get("reservation_id"));
    }
    result.put("supplierId",c.get("supplier_id"));
    return result;
  }

  public List<Map<String,Object>> goodsEvents(String caseId) {
    Identity i=s.access.current();
    goods.get(caseId); // Verify both the scope and the immutable chain of physical evidence.
    return s.lower(s.db.queryForList(
        "select id,case_id,line_no,kind,quantity,evidence_ref,sequence_no,created_at "
        +"from cs_conditional_goods_event where case_id=? and entity_id=? order by sequence_no",caseId,i.entityId()));
  }
}
