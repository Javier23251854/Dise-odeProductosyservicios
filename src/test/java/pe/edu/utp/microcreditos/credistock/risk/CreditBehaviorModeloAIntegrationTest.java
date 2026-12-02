package pe.edu.utp.microcreditos.credistock.risk;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.CryptoSupport;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import pe.edu.utp.microcreditos.credistock.conditional.ConditionalTrancheCreditService;
import pe.edu.utp.microcreditos.credistock.finance.FinancialEngine;

@SpringBootTest
@Transactional
public class CreditBehaviorModeloAIntegrationTest {

  @Autowired private CreditBehaviorFeatureService featureService;
  @Autowired private JdbcTemplate db;
  @Autowired private CommercialSupport s;

  private String entityId;
  private String commerceId;
  private String supplierId;
  private String adminUser;
  private String poolId;
  private String lineId;

  @BeforeEach
  void setup() {
    String x = UUID.randomUUID().toString().substring(0, 8);
    entityId = "ent-cbs-" + x;
    commerceId = "com-cbs-" + x;
    supplierId = "sup-cbs-" + x;
    adminUser = "adm-cbs-" + x;
    poolId = "pol-cbs-" + x;
    lineId = "lin-cbs-" + x;

    long now = System.currentTimeMillis();
    db.update("insert into cs_entity values(?,?,true)", entityId, "Entidad CBS Test");
    db.update("insert into cs_audit_head values(?,0,?)", entityId, "0".repeat(64));
    db.update("insert into cs_person values(?,true)", "p-" + adminUser);
    db.update("insert into cs_account(id,person_id,username,password_hash,active,mfa_enabled,mfa_last_step,failures,locked_until,recovery_expires) values(?,?,?,'h',true,false,0,0,0,0)",
        adminUser, "p-" + adminUser, adminUser);
    db.update("insert into cs_membership values(?,?,?,true)", adminUser, entityId, "ENTIDAD_ADMIN");
    db.update("insert into cs_commerce(id,entity_id,owner_account,synthetic) values(?,?,?,true)", commerceId, entityId, adminUser);
    db.update("insert into cs_supplier values(?,?,?,?,?,?,?,?,?,0,?,0,?)",
        supplierId, entityId, "Sup Test", "RUC", "CONV",
        LocalDate.now().minusYears(1), LocalDate.now().plusYears(1),
        "DEV", "HABILITADO", "bank-cbs", "SEED");
    db.update("insert into cs_catalog_item values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
        "prod-1", entityId, supplierId, "SKU-1", "Producto 1", "NIU", "UNIDAD",
        BigDecimal.ONE, new BigDecimal("400.00"), BigDecimal.ZERO, BigDecimal.ZERO,
        true, new BigDecimal("100.000"), now + 86400000L, 0L);
    db.update("insert into cs_risk_pool values(?,?,?,?,true,0)", poolId, entityId, "Pool-" + x, new BigDecimal("50000.00"));
    db.update("insert into cs_risk_line values(?,?,?,?,?,true,0)", lineId, entityId, poolId, commerceId, new BigDecimal("20000.00"));
  }

  record ModelAFixture(String commitmentId, String caseId, String trancheId, String creditId) {}

  private ModelAFixture createModelACredit(LocalDate startDate, List<LocalDate> dueDates, BigDecimal principal, LocalDate effectiveDate, long createdAtMillis) {
    String intentId = UUID.randomUUID().toString();
    String orderId = UUID.randomUUID().toString();
    String evalId = UUID.randomUUID().toString();
    String resId = UUID.randomUUID().toString();
    String commId = UUID.randomUUID().toString();
    String caseId = UUID.randomUUID().toString();
    String allocId = UUID.randomUUID().toString();
    String trancheId = UUID.randomUUID().toString();
    String creditId = UUID.randomUUID().toString();
    String eventId = UUID.randomUUID().toString();

    // Order & terms
    Map<String, Object> lineItem = Map.of(
        "productId", "prod-1", "lineNo", 1, "baseUnit", "NIU", "baseQuantity", new BigDecimal("10.000"),
        "unitPrice", principal, "subtotal", principal,
        "taxTotal", BigDecimal.ZERO, "grossTotal", principal,
        "eligibleTotal", principal);
    String snap = s.encode(Map.of("lines", List.of(lineItem)));

    String snapHash = CryptoSupport.hash(snap);
    db.update("insert into cs_commercial_order(id, entity_id, commerce_id, supplier_id, current_revision, status, created_by, created_at, create_key, create_hash) values(?,?,?,?,1,'CONFIRMADO',?,?,?,?)",
        orderId, entityId, commerceId, supplierId, adminUser, createdAtMillis, "ORD-" + orderId.substring(0, 8), snapHash);
    db.update("insert into cs_order_revision(order_id, revision, entity_id, supplier_version, account_id, commerce_version, declared_contribution, shipping, total, eligible_total, policy_id, snapshot_json, created_at, hold_until) values(?,1,?,0,?,0,0,0,?,?,?,?,?,-1)",
        orderId, entityId, adminUser, principal, principal, "CS-ORDER-SIM-1", snap, createdAtMillis);
    db.update("insert into cs_order_line(order_id, revision, line_no, product_id, quantity, base_quantity, net, tax, total, eligible_total) values(?,1,1,?,?,?,?,?,?,?)",
        orderId, "prod-1", new BigDecimal("10.000"), new BigDecimal("10.000"), principal, BigDecimal.ZERO, principal, principal);

    var terms = new FinancialEngine.Terms("PEN", principal, BigDecimal.ZERO, startDate, dueDates, BigDecimal.ZERO, BigDecimal.ZERO);
    var schedule = FinancialEngine.simulate(terms);
    String schedJson = s.encode(schedule);
    String schedHash = CryptoSupport.hash(schedJson);

    String simId = UUID.randomUUID().toString();
    db.update("insert into cs_financing_intent(id, entity_id, order_id, revision, amount, policy_id, request_key, request_hash, status, created_at) values(?,?,?,1,?,'POLICY',?,?,?,?)",
        intentId, entityId, orderId, principal, "rk-" + intentId.substring(0, 8), "rh", "CREADA", createdAtMillis);
    db.update("insert into cs_fin_simulation(id, entity_id, commerce_id, intent_id, policy_id, mode, request_key, request_hash, input_json, result_json, result_hash, created_by, created_at) values(?,?,?,?,?,'SIMULACION',?,?,?,?,?,?,?)",
        simId, entityId, commerceId, intentId, FinancialEngine.POLICY, "sk-" + intentId.substring(0, 8), "sh", s.encode(terms), schedJson, schedHash, adminUser, createdAtMillis);
    db.update("insert into cs_risk_evaluation(id, entity_id, commerce_id, line_id, intent_id, simulation_id, policy_id, mode, request_key, request_hash, snapshot_json, snapshot_hash, result_json, status, version, created_by, created_at) values(?,?,?,?,?,?,?,'SIMULACION',?,?,?,?,?,'APROBADA_SIMULACION',0,?,?)",
        evalId, entityId, commerceId, lineId, intentId, simId, "CS-EVAL-SIM-2", "ek-" + evalId.substring(0, 8), "h", "{}", "sh", "{}", adminUser, createdAtMillis);
    db.update("insert into cs_risk_reservation(id, entity_id, line_id, intent_id, evaluation_id, amount, expires_at, status, version, created_at) values(?,?,?,?,?,?,?,'RESERVADA',1,?)",
        resId, entityId, lineId, intentId, evalId, principal, createdAtMillis + 7L * 86400000L, createdAtMillis);

    Map<String, Object> contractTerms = new LinkedHashMap<>();
    contractTerms.put("trancheSchedulePolicy", ConditionalTrancheCreditService.SCHEDULE_POLICY);
    contractTerms.put("schedule", schedule);
    contractTerms.put("orderSnapshot", snap);
    String contractJson = s.encode(contractTerms);

    db.update("insert into cs_conditional_commitment(id, entity_id, evaluation_id, reservation_id, order_id, order_revision, commerce_id, supplier_id, policy_id, currency, approved_cap, contract_json, contract_hash, status, expires_at, version, request_key, request_hash, created_by, created_at) values(?,?,?,?,?,1,?,?,'CS-CONDITIONAL-SIM-1','PEN',?,?,?,'VIGENTE',?,0,?,?,?,?)",
        commId, entityId, evalId, resId, orderId, commerceId, supplierId, principal, contractJson, CryptoSupport.hash(contractJson),
        createdAtMillis + 7L * 86400000L, "rk-" + commId, "rh-" + commId, adminUser, createdAtMillis);

    db.update("insert into cs_conditional_goods_case(id, entity_id, commitment_id, status, order_snapshot_json, order_snapshot_hash, version, last_hash, created_by, created_at, open_key, open_hash) values(?,?,?,'CONFORME_TOTAL',?,?,0,?,?,?,?,?)",
        caseId, entityId, commId, snap, snapHash, "0".repeat(64), adminUser, createdAtMillis, "ok-" + caseId, "oh-" + caseId);

    db.update("insert into cs_conditional_goods_line(case_id, entity_id, line_no, product_id, base_unit, ordered_base, eligible_total) values(?,?,?,?,'NIU',?,?)",
        caseId, entityId, 1, "prod-1", new BigDecimal("10.000"), principal);

    db.update("insert into cs_conditional_goods_event(id, entity_id, case_id, commitment_id, sequence_no, line_no, kind, quantity, evidence_ref, actor_id, request_key, request_hash, previous_hash, event_hash, created_at) values(?,?,?,?,1,1,'ACEPTACION',?,'EVID',?,?,?,?,?,?)",
        eventId, entityId, caseId, commId, new BigDecimal("10.000"), adminUser, "rk-" + eventId, "rh-" + eventId, "0".repeat(64), "eh-" + eventId, createdAtMillis);

    db.update("insert into cs_conditional_funding_allocation(id, entity_id, commitment_id, goods_event_id, quantity, amount, status, request_key, request_hash, created_at) values(?,?,?,?,?,?,'CONFIRMADA',?,?,?)",
        allocId, entityId, commId, eventId, new BigDecimal("10.000"), principal, "rk-" + allocId, "rh-" + allocId, createdAtMillis);

    db.update("insert into cs_conditional_disbursement_tranche(id, entity_id, commitment_id, allocation_id, amount, status, instruction_key, account_hash, authorization_hash, external_ref, version, created_at) values(?,?,?,?,?,'CONFIRMADO',?,?,'auth','ext',0,?)",
        trancheId, entityId, commId, allocId, principal, "ik-" + trancheId, "ah", createdAtMillis);

    db.update("insert into cs_conditional_tranche_credit(id, entity_id, tranche_id, principal, effective_date, schedule_json, schedule_hash, status, created_at) values(?,?,?,?,?,?,?,'ACTIVA_SIMULACION',?)",
        creditId, entityId, trancheId, principal, java.sql.Date.valueOf(effectiveDate), schedJson, schedHash, createdAtMillis);

    return new ModelAFixture(commId, caseId, trancheId, creditId);
  }

  @Test
  void sinHistorialCrediticioNiModeloANiLegacy() {
    LocalDate cutoff = LocalDate.now();
    CreditBehaviorProfile profile = featureService.extractProfile(db, entityId, commerceId, cutoff);
    assertEquals(0, profile.previousCredits());
    assertEquals(0, profile.maturedInstallments());
    assertEquals(0, profile.installmentsPaidOnTime());
    assertEquals(0, profile.maxObservedDpd());
    assertFalse(profile.sufficientEvidence());
    assertTrue(profile.reasons().contains("SIN_HISTORIAL_CREDITICIO_SUFICIENTE"));
    assertNull(CreditBehaviorFeatureService.calculateScore(profile));
  }

  @Test
  void asOfAntesYDespuesDeConfirmacionTranche() {
    LocalDate today = LocalDate.now();
    LocalDate effectiveDate = today.minusDays(30);
    LocalDate dueDate = today.minusDays(10);
    // Explicit past epoch milliseconds for deterministic as-of testing (UTC-safe)
    long createdAtMillis = effectiveDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();

    ModelAFixture fix = createModelACredit(effectiveDate, List.of(dueDate), new BigDecimal("1000.00"), effectiveDate, createdAtMillis);

    // 1. Cutoff BEFORE credit effective date and creation
    LocalDate cutBefore = effectiveDate.minusDays(5);
    CreditBehaviorProfile profBefore = featureService.extractProfile(db, entityId, commerceId, cutBefore);
    assertEquals(0, profBefore.previousCredits(), "No debe contar crédito no existente a la fecha de corte");
    assertEquals(0, profBefore.maturedInstallments());

    // 2. Cutoff AFTER effective date but BEFORE due date
    LocalDate cutMid = effectiveDate.plusDays(10); // 20 days ago, before due date
    CreditBehaviorProfile profMid = featureService.extractProfile(db, entityId, commerceId, cutMid);
    assertEquals(1, profMid.previousCredits(), "Debe reconocer 1 crédito confirmado");
    assertEquals(0, profMid.maturedInstallments(), "Cuota aún no madura al corte");

    // 3. Cutoff AFTER due date, UNPAID
    LocalDate cutAfter = today;
    CreditBehaviorProfile profAfter = featureService.extractProfile(db, entityId, commerceId, cutAfter);
    assertEquals(1, profAfter.previousCredits());
    assertEquals(1, profAfter.maturedInstallments(), "Cuota vencida debe ser cuota madura");
    assertEquals(0, profAfter.installmentsPaidOnTime());
    assertEquals(10, profAfter.maxObservedDpd(), "DPD debe ser 10 días de mora");
  }

  @Test
  void pagoEnFechaValorOtorgaDpdCero() {
    LocalDate today = LocalDate.now();
    LocalDate effectiveDate = today.minusDays(30);
    LocalDate dueDate = today.minusDays(10);
    long createdAtMillis = effectiveDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();

    ModelAFixture fix = createModelACredit(effectiveDate, List.of(dueDate), new BigDecimal("1000.00"), effectiveDate, createdAtMillis);

    // Insert payment on due date (on time)
    long payMillis = dueDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
    db.update("insert into cs_conditional_tranche_payment values(?,?,?,?,?,?,?,?,?,?)",
        "pay-1", entityId, fix.creditId(), 1, new BigDecimal("1000.00"), java.sql.Date.valueOf(dueDate), "rk-p1", "rh-p1", adminUser, payMillis);

    CreditBehaviorProfile prof = featureService.extractProfile(db, entityId, commerceId, today);
    assertEquals(1, prof.previousCredits());
    assertEquals(1, prof.maturedInstallments());
    assertEquals(1, prof.installmentsPaidOnTime());
    assertEquals(0, prof.maxObservedDpd(), "Pago puntual en fecha de vencimiento otorga DPD = 0");
    assertEquals(new BigDecimal("1.0000"), prof.onTimePaymentRate());
  }

  @Test
  void ajustePorReintegroSatisfaceCuota() {
    LocalDate today = LocalDate.now();
    LocalDate effectiveDate = today.minusDays(30);
    LocalDate dueDate = today.minusDays(10);
    long createdAtMillis = effectiveDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();

    ModelAFixture fix = createModelACredit(effectiveDate, List.of(dueDate), new BigDecimal("1000.00"), effectiveDate, createdAtMillis);

    // Insert dispute, supplier refund, refund outbox and adjustment
    String dispId = UUID.randomUUID().toString();
    String noteId = UUID.randomUUID().toString();
    String outboxId = UUID.randomUUID().toString();
    String adjId = UUID.randomUUID().toString();

    db.update("insert into cs_conditional_tranche_dispute(id,entity_id,commitment_id,case_id,line_no,tranche_id,credit_id,quantity,amount,reason,status,request_key,request_hash,actor_id,created_at) values(?,?,?,?,1,?,?,?,?,'Disputa','AJUSTADA','rk-d','rh-d',?,?)",
        dispId, entityId, fix.commitmentId(), fix.caseId(), fix.trancheId(), fix.creditId(), new BigDecimal("10.000"), new BigDecimal("1000.00"), adminUser, createdAtMillis);
    db.update("insert into cs_conditional_supplier_refund(id,entity_id,dispute_id,amount,reference,status,request_key,request_hash,actor_id,created_at) values(?,?,?,?,?,'PROCESADA','rk-n','rh-n',?,?)",
        noteId, entityId, dispId, new BigDecimal("1000.00"), "NC-1", adminUser, createdAtMillis);
    db.update("insert into cs_conditional_tranche_refund_outbox(id,entity_id,refund_note_id,dispute_id,tranche_id,credit_id,instruction_key,amount,payload_json,payload_hash,status,external_ref,authorized_by,version,created_at) values(?,?,?,?,?,?,?,?,?,'h','CONFIRMADO','ext',?,0,?)",
        outboxId, entityId, noteId, dispId, fix.trancheId(), fix.creditId(), "ik-ref", new BigDecimal("1000.00"), "{}", adminUser, createdAtMillis);

    long adjMillis = dueDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
    db.update("insert into cs_conditional_tranche_adjustment(id,entity_id,credit_id,dispute_id,refund_outbox_id,sequence_no,delta,value_date,reversal_of,reason,actor_id,created_at,entry_hash) values(?,?,?,?,?,1,?,?,null,'Ajuste',?,?,'eh')",
        adjId, entityId, fix.creditId(), dispId, outboxId, new BigDecimal("-1000.00"), java.sql.Date.valueOf(dueDate), adminUser, adjMillis);

    CreditBehaviorProfile prof = featureService.extractProfile(db, entityId, commerceId, today);
    assertEquals(1, prof.previousCredits());
    assertEquals(1, prof.maturedInstallments());
    assertEquals(1, prof.installmentsPaidOnTime(), "Ajuste total de deuda en fecha valor satisface la cuota sin mora");
    assertEquals(0, prof.maxObservedDpd());
  }

  @Test
  void tresCuotasPuntualesDanEvidenciaSuficienteYScoreCien() {
    LocalDate today = LocalDate.now();
    LocalDate effectiveDate = today.minusDays(90);
    LocalDate due1 = today.minusDays(60);
    LocalDate due2 = today.minusDays(30);
    LocalDate due3 = today.minusDays(5);
    long createdAtMillis = effectiveDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();

    ModelAFixture fix = createModelACredit(effectiveDate, List.of(due1, due2, due3), new BigDecimal("3000.00"), effectiveDate, createdAtMillis);

    // Pay all 3 installments on time
    db.update("insert into cs_conditional_tranche_payment values(?,?,?,?,?,?,?,?,?,?)",
        "pay-1", entityId, fix.creditId(), 1, new BigDecimal("1000.00"), java.sql.Date.valueOf(due1), "rk-p1", "rh-p1", adminUser, createdAtMillis);
    db.update("insert into cs_conditional_tranche_payment values(?,?,?,?,?,?,?,?,?,?)",
        "pay-2", entityId, fix.creditId(), 2, new BigDecimal("1000.00"), java.sql.Date.valueOf(due2), "rk-p2", "rh-p2", adminUser, createdAtMillis);
    db.update("insert into cs_conditional_tranche_payment values(?,?,?,?,?,?,?,?,?,?)",
        "pay-3", entityId, fix.creditId(), 3, new BigDecimal("1000.00"), java.sql.Date.valueOf(due3), "rk-p3", "rh-p3", adminUser, createdAtMillis);

    CreditBehaviorProfile prof = featureService.extractProfile(db, entityId, commerceId, today);
    assertEquals(1, prof.previousCredits());
    assertEquals(3, prof.maturedInstallments());
    assertEquals(3, prof.installmentsPaidOnTime());
    assertEquals(new BigDecimal("1.0000"), prof.onTimePaymentRate());
    assertEquals(0, prof.maxObservedDpd());
    assertTrue(prof.sufficientEvidence(), "Con 3 cuotas maduras la evidencia es suficiente");
    assertEquals(new BigDecimal("100.00"), CreditBehaviorFeatureService.calculateScore(prof));
  }
}
