package pe.edu.utp.microcreditos.credistock.risk;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.Identity;
import pe.edu.utp.microcreditos.credistock.finance.FinancialEngine;
import tools.jackson.databind.JsonNode;

/**
 * Bloque C4 acceptance test suite:
 * Full explainability: features -> rules -> reasons -> snapshot -> API.
 */
@SpringBootTest
@Transactional
public class ExplainabilityIntegrationTest {

  @Autowired private RiskEvaluation riskEvaluation;
  @Autowired private JdbcTemplate db;
  @Autowired private pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport commercialSupport;

  private final String entity = "entidad-a";
  private final String admin = "admin-a";
  private final String commerceUser = "comercio-a";
  private String lineId;
  private String simulationId;
  private String commerceId;
  private String intentId;
  private String orderId;
  private String batchId;
  private long now;

  @BeforeEach
  void setup() {
    now = System.currentTimeMillis();
    commerceId = db.queryForObject(
        "select c.id from cs_commerce c join cs_account a on a.id=c.owner_account where a.username=?",
        String.class,
        commerceUser);
    lineId = db.queryForObject(
        "select id from cs_risk_line where entity_id=? and commerce_id=?",
        String.class,
        entity,
        commerceId);

    orderId = UUID.randomUUID().toString();
    String accountId = db.queryForObject("select id from cs_account where username=?", String.class, commerceUser);

    db.update(
        "insert into cs_commercial_order(id,entity_id,commerce_id,supplier_id,current_revision,status,created_by,created_at,create_key,create_hash) "
            + "values(?,'entidad-a',?,'supplier-a',1,'SOLICITADO',?,?,'key-ord-c4','hash-ord-c4')",
        orderId, commerceId, accountId, now);

    db.update(
        "insert into cs_order_revision(order_id,revision,entity_id,supplier_version,account_id,commerce_version,declared_contribution,shipping,total,eligible_total,policy_id,snapshot_json,created_at,hold_until) "
            + "values(?,1,'entidad-a',0,'bank-a',0,0,0,100,100,'POLICY','{}',?,?)",
        orderId, now, now + 86400000L);

    db.update(
        "insert into cs_order_line(order_id,revision,line_no,product_id,quantity,base_quantity,net,tax,total,eligible_total) "
            + "values(?,1,1,'product-box-a',1,12,50,9,59,59)",
        orderId);

    db.update(
        "insert into cs_stock_hold(order_id,revision,product_id,quantity_base,expires_at,status) "
            + "values(?,1,'product-box-a',12,?,'ACTIVA')",
        orderId, now + 86400000L);

    intentId = UUID.randomUUID().toString();
    db.update(
        "insert into cs_financing_intent(id,entity_id,order_id,revision,amount,policy_id,request_key,request_hash,status,created_at) "
            + "values(?,'entidad-a',?,1,100,'POLICY','key-int-c4','hash-int-c4','CREADA',?)",
        intentId, orderId, now);

    FinancialEngine.Terms terms = new FinancialEngine.Terms(
        "PEN",
        new BigDecimal("100.00"),
        new BigDecimal("0.100000"),
        LocalDate.now().plusDays(1),
        List.of(LocalDate.now().plusDays(30)),
        BigDecimal.ZERO,
        BigDecimal.ZERO);
    FinancialEngine.Schedule schedule = FinancialEngine.simulate(terms);

    simulationId = UUID.randomUUID().toString();
    String schedJson = commercialSupport.encode(schedule);
    String termsJson = commercialSupport.encode(schedule.terms());
    db.update(
        "insert into cs_fin_simulation(id,entity_id,commerce_id,intent_id,policy_id,mode,request_key,request_hash,input_json,result_json,result_hash,created_by,created_at) "
            + "values(?,'entidad-a',?,?,?,'SIMULACION','key-sim-c4','hash-sim-c4',?,?,?,?,?)",
        simulationId, commerceId, intentId, FinancialEngine.POLICY, termsJson, schedJson, pe.edu.utp.microcreditos.credistock.CryptoSupport.hash(schedJson), accountId, now);

    batchId = UUID.randomUUID().toString();
    db.update(
        "insert into cs_import_batch(id,entity_id,source_id,request_key,request_hash,created_at,actor_id,valid_count,incomplete_count,rejected_count,duplicate_count) "
            + "values(?,'entidad-a','source-a',?,'hash-batch',?,?,-1,0,0,0)",
        batchId, "req-batch-" + batchId.substring(0, 8), now, accountId);
  }

  private void insertHistoryEvent(String externalId, String type, LocalDate date, String amount) {
    db.update(
        "insert into cs_history_event(id,entity_id,source_id,commerce_id,external_id,event_type,event_date,amount,currency,original_external_id,payload_hash,batch_id) "
            + "values(?,'entidad-a','source-a',?,?,?,?,?,'PEN',null,'dummy-hash',?)",
        UUID.randomUUID().toString(), commerceId, externalId, type, java.sql.Date.valueOf(date), new BigDecimal(amount), batchId);
  }

  private void authenticateAdmin() {
    String userId = db.queryForObject("select id from cs_account where username=?", String.class, admin);
    String sid = UUID.randomUUID().toString();
    long exp = System.currentTimeMillis() + 86400000L;
    db.update(
        "insert into cs_session(id,account_id,entity_id,revoked,expires_at,stepup_until) "
            + "values(?,?,?,false,?,?)",
        sid, userId, entity, exp, exp);
    var identity = new Identity(userId, entity, sid, "ENTIDAD_ADMIN", exp);
    org.springframework.security.core.context.SecurityContextHolder.getContext()
        .setAuthentication(
            new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                identity, null, List.of()));
  }

  private RiskRequests.Evaluate buildRequest(BigDecimal income, BigDecimal expenses, String key) {
    return buildRequestWithPolicy(income, expenses, key, RiskEngineV2.POLICY);
  }

  private RiskRequests.Evaluate buildRequestWithPolicy(BigDecimal income, BigDecimal expenses, String key, String policyId) {
    var period = new RiskEngine.Period(
        1,
        income,
        expenses,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        "SIM-EVIDENCIA-C4",
        RiskEngine.Nature.DECLARADO);

    return new RiskRequests.Evaluate(
        simulationId,
        lineId,
        key,
        LocalDate.now(),
        RiskEngine.IdentityCheck.VERIFICADO_SIMULACION,
        RiskEngine.FraudCheck.SIN_ALERTAS_SIMULACION,
        "SIM-ID-C4",
        "SIM-FRAUD-C4",
        List.of(period),
        policyId);
  }

  private Optional<JsonNode> findReason(JsonNode resultNode, String code) {
    JsonNode reasons = resultNode.path("reasons");
    if (reasons.isArray()) {
      for (JsonNode r : reasons) {
        if (code.equals(r.path("code").asString())) {
          return Optional.of(r);
        }
      }
    }
    return Optional.empty();
  }

  @Test
  void testP4ReturnRateWarningVisibleAndPersisted() {
    authenticateAdmin();
    LocalDate today = LocalDate.now();

    // 4 purchases of 100 on distinct days: gross = 400
    insertHistoryEvent("EXT-P4-01", "COMPRA", today.minusDays(40), "100.00");
    insertHistoryEvent("EXT-P4-02", "COMPRA", today.minusDays(30), "100.00");
    insertHistoryEvent("EXT-P4-03", "COMPRA", today.minusDays(20), "100.00");
    insertHistoryEvent("EXT-P4-04", "COMPRA", today.minusDays(10), "100.00");
    // Return event of 80: returnRate = 80 / 400 = 0.2000 (20.00%) > 0.15
    insertHistoryEvent("EXT-P4-RET", "DEVOLUCION", today.minusDays(5), "80.00");

    var req = buildRequest(new BigDecimal("5000.00"), new BigDecimal("500.00"), "eval-p4-ret-01");
    var res = riskEvaluation.create(req);
    String evalId = (String) res.get("id");

    var resultNode = (JsonNode) res.get("result");
    var reasonOpt = findReason(resultNode, "TRANSACTIONAL_RETURN_RATE_WARNING");
    assertTrue(reasonOpt.isPresent(), "Expected TRANSACTIONAL_RETURN_RATE_WARNING to be present in reasons");
    JsonNode r = reasonOpt.get();
    assertEquals(0.20, r.path("value").asDouble(), 0.001);
    assertTrue(r.path("message").asString().contains("20.00%"), "Message should mention formatted percentage");

    // Verify snapshot persistence and replayability
    var fetched = riskEvaluation.get(evalId);
    assertTrue((Boolean) fetched.get("reproduced"));
    var fetchedResult = (JsonNode) fetched.get("result");
    var fetchedReasonOpt = findReason(fetchedResult, "TRANSACTIONAL_RETURN_RATE_WARNING");
    assertTrue(fetchedReasonOpt.isPresent(), "Expected TRANSACTIONAL_RETURN_RATE_WARNING in replayed evaluation");
    assertEquals(0.20, fetchedReasonOpt.get().path("value").asDouble(), 0.001);
  }

  @Test
  void testP5CancellationRateWarningVisibleAndPersisted() {
    authenticateAdmin();
    LocalDate today = LocalDate.now();

    // 4 purchases of 200 on distinct days
    insertHistoryEvent("EXT-P5-01", "COMPRA", today.minusDays(40), "200.00");
    insertHistoryEvent("EXT-P5-02", "COMPRA", today.minusDays(30), "200.00");
    insertHistoryEvent("EXT-P5-03", "COMPRA", today.minusDays(20), "200.00");
    insertHistoryEvent("EXT-P5-04", "COMPRA", today.minusDays(10), "200.00");
    // 1 cancellation event: 1 / (4 + 1) = 0.2000 (20.00%) > 0.15
    insertHistoryEvent("EXT-P5-CAN", "ANULACION", today.minusDays(5), "0.00");

    var req = buildRequest(new BigDecimal("5000.00"), new BigDecimal("500.00"), "eval-p5-can-01");
    var res = riskEvaluation.create(req);
    String evalId = (String) res.get("id");

    var resultNode = (JsonNode) res.get("result");
    var reasonOpt = findReason(resultNode, "TRANSACTIONAL_CANCELLATION_RATE_WARNING");
    assertTrue(reasonOpt.isPresent(), "Expected TRANSACTIONAL_CANCELLATION_RATE_WARNING to be present in reasons");
    JsonNode r = reasonOpt.get();
    assertEquals(0.20, r.path("value").asDouble(), 0.001);
    assertTrue(r.path("message").asString().contains("20.00%"), "Message should mention formatted percentage");

    // Verify snapshot persistence and replayability
    var fetched = riskEvaluation.get(evalId);
    assertTrue((Boolean) fetched.get("reproduced"));
    var fetchedResult = (JsonNode) fetched.get("result");
    var fetchedReasonOpt = findReason(fetchedResult, "TRANSACTIONAL_CANCELLATION_RATE_WARNING");
    assertTrue(fetchedReasonOpt.isPresent(), "Expected TRANSACTIONAL_CANCELLATION_RATE_WARNING in replayed evaluation");
    assertEquals(0.20, fetchedReasonOpt.get().path("value").asDouble(), 0.001);
  }

  @Test
  void testP2IrregularPurchasesWarningVisible() {
    authenticateAdmin();
    LocalDate today = LocalDate.now();

    // Gaps: purchase at -80, -79, -10.
    // Distinct days = 3. Gaps = [1, 69]. Mean = 35. StdDev = 34. CV = 34 / 35 = 0.9714 > 0.70
    insertHistoryEvent("EXT-P2-01", "COMPRA", today.minusDays(80), "200.00");
    insertHistoryEvent("EXT-P2-02", "COMPRA", today.minusDays(79), "200.00");
    insertHistoryEvent("EXT-P2-03", "COMPRA", today.minusDays(10), "200.00");

    var req = buildRequest(new BigDecimal("5000.00"), new BigDecimal("500.00"), "eval-p2-irreg-01");
    var res = riskEvaluation.create(req);

    var resultNode = (JsonNode) res.get("result");
    var reasonOpt = findReason(resultNode, "TRANSACTIONAL_IRREGULAR_PURCHASES_WARNING");
    assertTrue(reasonOpt.isPresent(), "Expected TRANSACTIONAL_IRREGULAR_PURCHASES_WARNING to be present");
    JsonNode r = reasonOpt.get();
    assertTrue(r.path("value").asDouble() > 0.70, "Value should be > 0.70");
    assertTrue(r.path("message").asString().contains("CV gap="), "Message should mention CV gap");
  }

  @Test
  void testP3TicketDispersionWarningVisible() {
    authenticateAdmin();
    LocalDate today = LocalDate.now();

    // Purchases on distinct days with high ticket dispersion
    insertHistoryEvent("EXT-P3-01", "COMPRA", today.minusDays(30), "10.00");
    insertHistoryEvent("EXT-P3-02", "COMPRA", today.minusDays(20), "10.00");
    insertHistoryEvent("EXT-P3-03", "COMPRA", today.minusDays(10), "1000.00");

    var req = buildRequest(new BigDecimal("5000.00"), new BigDecimal("500.00"), "eval-p3-disp-01");
    var res = riskEvaluation.create(req);

    var resultNode = (JsonNode) res.get("result");
    var reasonOpt = findReason(resultNode, "TRANSACTIONAL_TICKET_DISPERSION_WARNING");
    assertTrue(reasonOpt.isPresent(), "Expected TRANSACTIONAL_TICKET_DISPERSION_WARNING to be present");
    JsonNode r = reasonOpt.get();
    assertTrue(r.path("value").asDouble() > 0.70, "Value should be > 0.70");
    assertTrue(r.path("message").asString().contains("CV ticket="), "Message should mention CV ticket");
  }

  @Test
  void testP6InsufficientCommercialHistoryProducesWarningsAndNullScore() {
    authenticateAdmin();
    LocalDate today = LocalDate.now();

    // Only 1 purchase: validPurchases < 3, distinctDays < 3, observedRelationshipDays < 14
    insertHistoryEvent("EXT-P6-01", "COMPRA", today.minusDays(5), "200.00");

    var req = buildRequest(new BigDecimal("5000.00"), new BigDecimal("500.00"), "eval-p6-insuf-01");
    var res = riskEvaluation.create(req);

    var resultNode = (JsonNode) res.get("result");
    assertEquals("OBSERVAR_DATOS_TRANSACCIONALES", resultNode.path("recommendation").asString());
    assertFalse(resultNode.path("approvable").asBoolean());
    assertTrue(resultNode.path("transactional").path("score").isNull(), "TS must be null when insufficient");
    assertFalse(resultNode.path("transactional").path("sufficientEvidence").asBoolean());

    // Verify structured insufficiency reasons
    assertTrue(findReason(resultNode, "OBSERVAR_DATOS_TRANSACCIONALES").isPresent());
    assertTrue(findReason(resultNode, "COMPRAS_INSUFICIENTES").isPresent());
    assertTrue(findReason(resultNode, "DIAS_COMPRA_INSUFICIENTES").isPresent());
    assertTrue(findReason(resultNode, "ANTIGUEDAD_OBSERVADA_INSUFICIENTE").isPresent());
  }

  @Test
  void testLowTransactionalScoreProducesCommercialReviewAndLowScoreReason() {
    authenticateAdmin();
    LocalDate today = LocalDate.now();

    // Disrupted history: low TS (< 40) but >= 3 purchases
    insertHistoryEvent("EXT-LOW-01", "COMPRA", today.minusDays(75), "1000.00");
    insertHistoryEvent("EXT-LOW-02", "COMPRA", today.minusDays(74), "10.00");
    insertHistoryEvent("EXT-LOW-03", "COMPRA", today.minusDays(1), "5.00");
    insertHistoryEvent("EXT-RET-01", "DEVOLUCION", today.minusDays(15), "1015.00");
    for (int i = 1; i <= 30; i++) {
      insertHistoryEvent("EXT-CAN-" + i, "ANULACION", today.minusDays(5), "0.00");
    }

    var req = buildRequest(new BigDecimal("5000.00"), new BigDecimal("500.00"), "eval-low-ts-02");
    var res = riskEvaluation.create(req);

    var resultNode = (JsonNode) res.get("result");
    assertEquals("REVISAR_COMPORTAMIENTO_COMERCIAL", resultNode.path("recommendation").asString());
    assertFalse(resultNode.path("approvable").asBoolean());
    double ts = resultNode.path("transactional").path("score").asDouble();
    assertTrue(ts < 40.0, "TS should be < 40");

    assertTrue(findReason(resultNode, "REVISAR_COMPORTAMIENTO_COMERCIAL").isPresent());
    var lowReasonOpt = findReason(resultNode, "TRANSACTIONAL_SCORE_LOW");
    assertTrue(lowReasonOpt.isPresent(), "TRANSACTIONAL_SCORE_LOW reason must be present");
    assertEquals(ts, lowReasonOpt.get().path("value").asDouble(), 0.001);
  }

  @Test
  void testInsufficientCapacityDominatesOverGoodTransactionalScore() {
    authenticateAdmin();
    LocalDate today = LocalDate.now();

    // Excellent commercial profile
    insertHistoryEvent("EXT-CAP-01", "COMPRA", today.minusDays(30), "500.00");
    insertHistoryEvent("EXT-CAP-02", "COMPRA", today.minusDays(20), "500.00");
    insertHistoryEvent("EXT-CAP-03", "COMPRA", today.minusDays(10), "500.00");
    insertHistoryEvent("EXT-CAP-04", "COMPRA", today.minusDays(2), "500.00");

    // Income 100, expenses 90 -> net cash 10. Installment ~100 -> Coverage ~0.10 < 1.25
    var req = buildRequest(new BigDecimal("100.00"), new BigDecimal("90.00"), "eval-low-cap-02");
    var res = riskEvaluation.create(req);

    var resultNode = (JsonNode) res.get("result");
    assertEquals("REVISAR_CAPACIDAD", resultNode.path("recommendation").asString(), "Coverage < 1.25 must dominate");
    assertFalse(resultNode.path("approvable").asBoolean());
    assertTrue(resultNode.path("transactional").path("score").asDouble() > 60.0, "TS should remain high");
    assertTrue(resultNode.path("capacity").path("minimumCoverage").asDouble() < 1.25);
    // V1 capacity reason preserved
    assertTrue(findReason(resultNode, "COBERTURA_MENOR_A_1_25_REQUIERE_REVISION").isPresent());
  }

  @Test
  void testInsufficientCreditBehaviorHistoryIsInformativeWithoutPenalty() {
    authenticateAdmin();
    LocalDate today = LocalDate.now();

    // Good commercial history + high capacity
    insertHistoryEvent("EXT-CB-01", "COMPRA", today.minusDays(30), "300.00");
    insertHistoryEvent("EXT-CB-02", "COMPRA", today.minusDays(20), "300.00");
    insertHistoryEvent("EXT-CB-03", "COMPRA", today.minusDays(10), "300.00");

    var req = buildRequest(new BigDecimal("5000.00"), new BigDecimal("500.00"), "eval-cbs-inf-01");
    var res = riskEvaluation.create(req);

    var resultNode = (JsonNode) res.get("result");
    assertEquals("APTO_PARA_REVISION", resultNode.path("recommendation").asString());
    assertTrue(resultNode.path("approvable").asBoolean());
    assertTrue(resultNode.path("creditBehavior").path("score").isNull(), "CBS should be null for no prior history");
    assertFalse(resultNode.path("creditBehavior").path("sufficientEvidence").asBoolean());

    // Informative reason must be present, not penalising
    var cbReasonOpt = findReason(resultNode, "CREDIT_BEHAVIOR_INSUFFICIENT_HISTORY");
    assertTrue(cbReasonOpt.isPresent(), "CREDIT_BEHAVIOR_INSUFFICIENT_HISTORY must be present");
    assertNull(cbReasonOpt.get().path("value").isNull() ? null : cbReasonOpt.get().path("value").asString());
  }

  @Test
  void testExactSnapshotReplayabilityWithoutDbRequeries() {
    authenticateAdmin();
    LocalDate today = LocalDate.now();

    insertHistoryEvent("EXT-SNAP-01", "COMPRA", today.minusDays(30), "200.00");
    insertHistoryEvent("EXT-SNAP-02", "COMPRA", today.minusDays(20), "200.00");
    insertHistoryEvent("EXT-SNAP-03", "COMPRA", today.minusDays(10), "200.00");
    insertHistoryEvent("EXT-SNAP-RET", "DEVOLUCION", today.minusDays(5), "40.00");

    var req = buildRequest(new BigDecimal("5000.00"), new BigDecimal("500.00"), "eval-replay-c4");
    var res = riskEvaluation.create(req);
    String evalId = (String) res.get("id");
    JsonNode originalResult = (JsonNode) res.get("result");

    // Insert subsequent facts that would change the evaluation if re-queried from DB
    insertHistoryEvent("EXT-SNAP-LATER1", "DEVOLUCION", today, "500.00");
    insertHistoryEvent("EXT-SNAP-LATER2", "ANULACION", today, "0.00");

    // Fetch historical evaluation: re-evaluates strictly from snapshot
    var fetched = riskEvaluation.get(evalId);
    assertTrue((Boolean) fetched.get("reproduced"), "Snapshot must reproduce exactly");
    JsonNode fetchedResult = (JsonNode) fetched.get("result");

    assertEquals(originalResult.path("recommendation").asString(), fetchedResult.path("recommendation").asString());
    assertEquals(
        originalResult.path("transactional").path("score").asDouble(),
        fetchedResult.path("transactional").path("score").asDouble(),
        0.001);

    // Exact reason equality: same size, same codes, same messages
    assertEquals(originalResult.path("reasons").size(), fetchedResult.path("reasons").size());
    for (int idx = 0; idx < originalResult.path("reasons").size(); idx++) {
      JsonNode origR = originalResult.path("reasons").get(idx);
      JsonNode fetchR = fetchedResult.path("reasons").get(idx);
      assertEquals(origR.path("code").asString(), fetchR.path("code").asString());
      assertEquals(origR.path("message").asString(), fetchR.path("message").asString());
    }
  }

  @Test
  void testV1PolicyEvaluatesWithStringReasonsUnaffected() {
    authenticateAdmin();

    // Create an evaluation requesting CS-EVAL-SIM-1 (V1)
    var req = buildRequestWithPolicy(new BigDecimal("5000.00"), new BigDecimal("500.00"), "eval-v1-comp-01", RiskEngine.POLICY);
    var res = riskEvaluation.create(req);

    assertEquals(RiskEngine.POLICY, res.get("policy_id"));
    var resultNode = (JsonNode) res.get("result");
    assertEquals("APTO_PARA_REVISION", resultNode.path("recommendation").asString());
    assertTrue(resultNode.path("reasons").isArray());

    // In V1, reasons are plain Strings, e.g. ["APTO_PARA_REVISION"] or empty/control codes
    for (JsonNode r : resultNode.path("reasons")) {
      assertTrue(r.isTextual(), "V1 reasons must be plain string elements");
    }
  }
}
