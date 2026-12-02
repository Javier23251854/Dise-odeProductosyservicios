package pe.edu.utp.microcreditos.credistock.conditional;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

import java.math.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.*;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import pe.edu.utp.microcreditos.credistock.finance.FinancialEngine;
import pe.edu.utp.microcreditos.credistock.servicing.ServicingEngine;

/** M6: one confirmed bank instruction -> exactly one new obligation; NEVER legacy credit rows. */
@Service
@Transactional
public class ConditionalTrancheCreditService {
  public static final String SCHEDULE_POLICY="CS-TRANCHE-RELATIVE-1";
  private final CommercialSupport s;
  private final ConditionalCommitmentService commitments;
  public ConditionalTrancheCreditService(CommercialSupport s,ConditionalCommitmentService commitments) {
    this.s=s;this.commitments=commitments;
  }

  /** Called inside the SAME database transaction as a simulated bank CONFIRMADO event. */
  Map<String,Object> confirm(Identity i,Map<String,Object> c,Map<String,Object> t) {
    var existing=s.db.queryForList("select * from cs_conditional_tranche_credit where tranche_id=? and entity_id=?",t.get("id"),i.entityId());
    if (!existing.isEmpty()) {
      require(decimal(existing.getFirst(),"principal").compareTo(decimal(t,"amount"))==0,"Principal del tramo inconsistente");
      return existing.getFirst();
    }
    var terms=s.json.readTree((String)c.get("contract_json"));
    require(SCHEDULE_POLICY.equals(terms.path("trancheSchedulePolicy").asString()),"Política de vencimientos por tramo no aceptada");
    FinancialEngine.Schedule original=s.json.treeToValue(terms.path("schedule"),FinancialEngine.Schedule.class);
    FinancialEngine.Terms frozen=FinancialEngine.normalize(original.terms());
    require(frozen.upfrontCost().signum()==0 && frozen.installmentCost().signum()==0,"El piloto no admite cargos por tramo");
    LocalDate valueDate=today();
    var dates=new ArrayList<LocalDate>();
    for(LocalDate due:frozen.dueDates())
      dates.add(valueDate.plusDays(ChronoUnit.DAYS.between(frozen.startDate(),due)));
    var newTerms=new FinancialEngine.Terms("PEN",decimal(t,"amount"),frozen.tea(),valueDate,dates,BigDecimal.ZERO,BigDecimal.ZERO);
    var schedule=FinancialEngine.simulate(newTerms);
    String json=s.encode(schedule);
    String creditId=id();
    s.db.update("insert into cs_conditional_tranche_credit(id,entity_id,tranche_id,principal,effective_date,schedule_json,schedule_hash,status,created_at) values(?,?,?,?,?,?,?,'ACTIVA_SIMULACION',?)",
        creditId,i.entityId(),t.get("id"),decimal(t,"amount"),java.sql.Date.valueOf(valueDate),json,CryptoSupport.hash(json),now());
    s.audit.append(i.entityId(),i.accountId(),"CONDITIONAL_PRINCIPAL_CONFIRMED",creditId);
    return s.one("select * from cs_conditional_tranche_credit where id=? and entity_id=?",creditId,i.entityId());
  }

  private Map<String,Object> credit(Identity i,String id) {
    var cr=s.one("select cr.* from cs_conditional_tranche_credit cr where cr.id=? and cr.entity_id=?",id,i.entityId());
    var t=s.one("select * from cs_conditional_disbursement_tranche where id=? and entity_id=?",cr.get("tranche_id"),i.entityId());
    var commitment=commitments.scope(i,(String)t.get("commitment_id"));
    if ("COMERCIO".equals(i.role()))
      require(i.accountId().equals(s.commerce(i,(String)commitment.get("commerce_id"),false).get("owner_account")),
          "Solo el titular consulta la obligación crediticia");
    require("CONFIRMADO".equals(t.get("status")) || "DISCREPANCIA".equals(t.get("status")),"Obligación sin confirmación financiera");
    require(CryptoSupport.hash((String)cr.get("schedule_json")).equals(cr.get("schedule_hash")),"Cronograma de tramo alterado");
    return cr;
  }

  /** Public read-only version token for optimistic simulated repayment commands. */
  public Map<String,Object> paymentVersion(String creditId) {
    Identity i=s.access.current();s.access.role(i,"ENTIDAD_ADMIN","ANALISTA","AUDITOR","COMERCIO");
    credit(i,creditId);
    long count=s.db.queryForObject("select count(*) from cs_conditional_tranche_payment where credit_id=? and entity_id=?",Long.class,creditId,i.entityId());
    return Map.of("creditId",creditId,"version",count);
  }

  public Map<String,Object> position(String creditId, LocalDate asOf) {
    Identity i=s.access.current();s.access.role(i,"ENTIDAD_ADMIN","ANALISTA","AUDITOR","COMERCIO");
    var cr=credit(i,creditId);
    // As-of before origination: this obligation did not exist at that date.
    require(!asOf.isBefore(((java.sql.Date)cr.get("effective_date")).toLocalDate()),
        "El tramo no estaba originado en la fecha consultada");
    FinancialEngine.Schedule schedule=s.json.readValue((String)cr.get("schedule_json"),FinancialEngine.Schedule.class);
    var adjustments=new ArrayList<ServicingEngine.Adjustment>();
    for(var a:s.db.queryForList("select * from cs_conditional_tranche_adjustment where credit_id=? and entity_id=? and value_date<=? order by value_date,sequence_no",creditId,i.entityId(),java.sql.Date.valueOf(asOf)))
      adjustments.add(new ServicingEngine.Adjustment((String)a.get("id"),decimal(a,"delta"),((java.sql.Date)a.get("value_date")).toLocalDate(),(String)a.get("reversal_of"),number(a,"sequence_no")));
    var payments=new ArrayList<ServicingEngine.Payment>();
    for(var p:s.db.queryForList("select * from cs_conditional_tranche_payment where credit_id=? and entity_id=? and value_date<=? order by value_date,sequence_no",creditId,i.entityId(),java.sql.Date.valueOf(asOf)))
      payments.add(new ServicingEngine.Payment((String)p.get("id"),decimal(p,"amount"),((java.sql.Date)p.get("value_date")).toLocalDate(),"PREPAGO_PLAZO",number(p,"sequence_no")));
    var pos=ServicingEngine.calculateWithPayments(schedule,adjustments,payments,BigDecimal.ZERO,asOf);
    return Map.of("creditId",creditId,"trancheId",cr.get("tranche_id"),"schedulePolicy",SCHEDULE_POLICY,"position",pos,"schedule",schedule);
  }

  /** Simulated repayment; not a gateway, and never backdated. */
  public Map<String,Object> pay(String creditId,ConditionalRequests.TranchePayment cmd) {
    Identity i=s.access.current();s.access.role(i,"COMERCIO","ENTIDAD_ADMIN");
    var cr=credit(i,creditId);
    var t=s.one("select * from cs_conditional_disbursement_tranche where id=? and entity_id=?",cr.get("tranche_id"),i.entityId());
    var c=commitments.locked(i,(String)t.get("commitment_id"));
    if ("COMERCIO".equals(i.role()))
      require(i.accountId().equals(s.commerce(i,(String)c.get("commerce_id"),true).get("owner_account")),"No es el titular del crédito");
    cr=s.one("select * from cs_conditional_tranche_credit where id=? and entity_id=? for update",creditId,i.entityId());
    var previous=s.db.queryForList("select * from cs_conditional_tranche_payment where credit_id=? and entity_id=? and request_key=?",creditId,i.entityId(),cmd.requestKey());
    if (!previous.isEmpty()) {
      require(s.hash(cmd).equals(previous.getFirst().get("request_hash")),"Clave reutilizada para pago distinto");
      return position(creditId,today());
    }
    long seq=s.db.queryForObject("select count(*) from cs_conditional_tranche_payment where credit_id=?",Long.class,creditId);
    require(seq==cmd.expectedVersion(),"Versión de pagos desactualizada");
    BigDecimal amount=cmd.amount().setScale(2,RoundingMode.UNNECESSARY);
    require(amount.signum()>0 && amount.compareTo(new BigDecimal("1000000.00"))<=0,"Importe de pago inválido");
    var p=position(creditId,today());
    ServicingEngine.Position before=(ServicingEngine.Position)p.get("position");
    require(amount.compareTo(before.total())<=0 && before.total().signum()>0,"Pago supera el saldo simulado actual");
    s.db.update("insert into cs_conditional_tranche_payment(id,entity_id,credit_id,sequence_no,amount,value_date,request_key,request_hash,actor_id,created_at) values(?,?,?,?,?,?,?,?,?,?)",
        id(),i.entityId(),creditId,seq+1,amount,java.sql.Date.valueOf(today()),cmd.requestKey(),s.hash(cmd),i.accountId(),now());
    var after=position(creditId,today());
    ServicingEngine.Position state=(ServicingEngine.Position)after.get("position");
    if(state.principal().signum()==0 && state.earnedInterest().signum()==0 && state.lateInterest().signum()==0) {
      s.db.update("update cs_conditional_tranche_credit set status='CERRADA_POR_PAGO' where id=? and entity_id=?",creditId,i.entityId());
    }
    s.audit.append(i.entityId(),i.accountId(),"CONDITIONAL_PAYMENT_SIMULATED",creditId);
    return after;
  }
}
