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
 * Bloque C1 acceptance test suite:
 * Frontend API and UI contract integration for Risk V1/V2 policies.
 */
@SpringBootTest
@Transactional
public class RiskUiContractIntegrationTest {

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
            + "values(?,'entidad-a',?,'supplier-a',1,'SOLICITADO',?,?,'key-ord-c1','hash-ord-c1')",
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
            + "values(?,'entidad-a',?,1,100,'POLICY','key-int-c1','hash-int-c1','CREADA',?)",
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
            + "values(?,'entidad-a',?,?,?,'SIMULACION','key-sim-c1','hash-sim-c1',?,?,?,?,?)",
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

  private void authenticateAnalyst() {
    String userId = db.queryForObject("select id from cs_account where username=?", String.class, "analista-a");
    String sid = UUID.randomUUID().toString();
    long exp = System.currentTimeMillis() + 86400000L;
    db.update(
        "insert into cs_session(id,account_id,entity_id,revoked,expires_at,stepup_until) "
            + "values(?,?,?,false,?,?)",
        sid, userId, entity, exp, exp);
    var identity = new Identity(userId, entity, sid, "ENTIDAD_ANALISTA", exp);
    org.springframework.security.core.context.SecurityContextHolder.getContext()
        .setAuthentication(
            new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                identity, null, List.of()));
  }

  private RiskRequests.Evaluate buildRequest(String key, String policyId) {
    var period = new RiskEngine.Period(
        1,
        new BigDecimal("5000.00"),
        new BigDecimal("500.00"),
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        "SIM-EVIDENCIA-C1",
        RiskEngine.Nature.DECLARADO);

    return new RiskRequests.Evaluate(
        simulationId,
        lineId,
        key,
        LocalDate.now(),
        RiskEngine.IdentityCheck.VERIFICADO_SIMULACION,
        RiskEngine.FraudCheck.SIN_ALERTAS_SIMULACION,
        "SIM-ID-C1",
        "SIM-FRAUD-C1",
        List.of(period),
        policyId);
  }

  @Test
  void testPostEvaluationExplicitV1CreatesV1Evaluation() {
    authenticateAdmin();

    var req = buildRequest("eval-c1-v1-explicit", RiskEngine.POLICY);
    var res = riskEvaluation.create(req);

    assertEquals(RiskEngine.POLICY, res.get("policy_id"));
    var resultNode = (JsonNode) res.get("result");
    assertEquals(RiskEngine.POLICY, resultNode.path("policyId").asString());
    // V1 contract exposes periods at top of result
    assertTrue(resultNode.path("periods").isArray(), "V1 result must contain periods array");
    assertTrue(resultNode.path("capacity").isMissingNode() || resultNode.path("capacity").isNull(), "V1 result must not contain capacity node");
    // V1 reasons are plain strings
    assertTrue(resultNode.path("reasons").isArray());
    for (JsonNode r : resultNode.path("reasons")) {
      assertTrue(r.isTextual(), "V1 reasons must be plain text strings");
    }
  }

  @Test
  void testPostEvaluationExplicitV2CreatesV2Evaluation() {
    authenticateAdmin();
    LocalDate today = LocalDate.now();
    insertHistoryEvent("EXT-C1-01", "COMPRA", today.minusDays(30), "200.00");
    insertHistoryEvent("EXT-C1-02", "COMPRA", today.minusDays(20), "200.00");
    insertHistoryEvent("EXT-C1-03", "COMPRA", today.minusDays(10), "200.00");

    var req = buildRequest("eval-c1-v2-explicit", RiskEngineV2.POLICY);
    var res = riskEvaluation.create(req);

    assertEquals(RiskEngineV2.POLICY, res.get("policy_id"));
    var resultNode = (JsonNode) res.get("result");
    assertEquals(RiskEngineV2.POLICY, resultNode.path("policyId").asString());

    // V2 contract exposes four clear dimensions:
    // 1. Capacity
    assertTrue(resultNode.path("capacity").isObject(), "V2 result must contain capacity object");
    assertTrue(resultNode.path("capacity").path("periods").isArray(), "V2 capacity must contain periods array");
    // 2. Transactional
    assertTrue(resultNode.path("transactional").isObject(), "V2 result must contain transactional object");
    assertFalse(resultNode.path("transactional").path("score").isNull(), "TS should be calculated");
    assertTrue(resultNode.path("transactional").path("features").isObject());
    assertTrue(resultNode.path("transactional").path("subScores").isObject());
    // 3. Credit Behavior
    assertTrue(resultNode.path("creditBehavior").isObject(), "V2 result must contain creditBehavior object");
    // 4. Structured reasons
    assertTrue(resultNode.path("reasons").isArray());
    for (JsonNode r : resultNode.path("reasons")) {
      assertTrue(r.isObject(), "V2 reasons must be structured objects");
      assertTrue(r.has("code"), "V2 reason must have code");
      assertTrue(r.has("message"), "V2 reason must have message");
    }
  }

  @Test
  void testPostEvaluationWithoutPolicyIdDefaultsToV1() {
    authenticateAdmin();

    var req = buildRequest("eval-c1-default-v1", null);
    var res = riskEvaluation.create(req);

    assertEquals(RiskEngine.POLICY, res.get("policy_id"), "Null policyId must default to V1 (CS-EVAL-SIM-1)");
  }

  @Test
  void testIdempotencyDifferentiatesV1AndV2ForSameSimulation() {
    authenticateAdmin();

    var reqV1 = buildRequest("eval-c1-key-v1", RiskEngine.POLICY);
    var resV1 = riskEvaluation.create(reqV1);
    assertEquals(RiskEngine.POLICY, resV1.get("policy_id"));

    var reqV2 = buildRequest("eval-c1-key-v2", RiskEngineV2.POLICY);
    var resV2 = riskEvaluation.create(reqV2);
    assertEquals(RiskEngineV2.POLICY, resV2.get("policy_id"));

    assertNotEquals(resV1.get("id"), resV2.get("id"), "V1 and V2 evaluations must be distinct instances");
  }

  @Test
  void testEvaluationsListExposesPolicyIdAndVersion() {
    authenticateAdmin();

    var reqV1 = buildRequest("eval-list-v1", RiskEngine.POLICY);
    riskEvaluation.create(reqV1);

    var reqV2 = buildRequest("eval-list-v2", RiskEngineV2.POLICY);
    riskEvaluation.create(reqV2);

    List<Map<String, Object>> list = riskEvaluation.list();
    assertFalse(list.isEmpty());

    boolean foundV1 = false, foundV2 = false;
    for (Map<String, Object> item : list) {
      assertNotNull(item.get("policy_id"), "Each evaluation in list must include policy_id");
      assertNotNull(item.get("version"), "Each evaluation in list must include version");
      if (RiskEngine.POLICY.equals(item.get("policy_id"))) foundV1 = true;
      if (RiskEngineV2.POLICY.equals(item.get("policy_id"))) foundV2 = true;
    }

    assertTrue(foundV1, "List must contain V1 evaluation with policy_id");
    assertTrue(foundV2, "List must contain V2 evaluation with policy_id");
  }

  @Test
  void testFourEyesDecisionWorkflowPreservedOnV2() {
    authenticateAdmin();
    LocalDate today = LocalDate.now();
    insertHistoryEvent("EXT-C1-DEC-01", "COMPRA", today.minusDays(30), "300.00");
    insertHistoryEvent("EXT-C1-DEC-02", "COMPRA", today.minusDays(20), "300.00");
    insertHistoryEvent("EXT-C1-DEC-03", "COMPRA", today.minusDays(10), "300.00");

    var req = buildRequest("eval-c1-four-eyes", RiskEngineV2.POLICY);
    var res = riskEvaluation.create(req);
    String evalId = (String) res.get("id");

    // Separation of duties: analyst decides
    String analystId = db.queryForObject("select id from cs_account where username=?", String.class, "analista-a");
    db.update("delete from cs_risk_mandate where entity_id=? and account_id=?", entity, analystId);
    db.update(
        "insert into cs_risk_mandate(entity_id,account_id,ceiling,valid_until,evidence_ref) values(?,?,?,?,?)",
        entity, analystId, new BigDecimal("10000.00"), java.time.LocalDate.now().plusDays(30), "SIM-MANDATE-C1");
    authenticateAnalyst();

    var decisionReq = new RiskRequests.Decision(
        0L,
        RiskRequests.DecisionKind.APROBAR_SIMULACION,
        "SIM-APROBADO-C1",
        "key-decision-c1");

    var decisionRes = riskEvaluation.decide(evalId, decisionReq);
    assertEquals("APROBADA_SIMULACION", decisionRes.get("status"));

    // Verify reservation was created in cs_risk_reservation
    int reservations = db.queryForObject(
        "select count(*) from cs_risk_reservation where evaluation_id=? and status='RESERVADA'",
        Integer.class,
        evalId);
    assertEquals(1, reservations, "Approved evaluation must create 1 active reservation");
  }
}
