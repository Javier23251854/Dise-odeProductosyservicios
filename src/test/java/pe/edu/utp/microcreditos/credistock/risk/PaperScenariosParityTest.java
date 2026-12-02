package pe.edu.utp.microcreditos.credistock.risk;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import pe.edu.utp.microcreditos.credistock.finance.FinancialEngine;

import java.io.File;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Validates strict mathematical parity between the Java implementation of
 * RiskEngineV2/TransactionalFeatureService and the independent Python oracle
 * (docs/paper/oracles/transactional_oracle.py) across all scenarios P0-P9.
 */
public class PaperScenariosParityTest {

  private final ObjectMapper mapper = new ObjectMapper();

  @Test
  @DisplayName("Java implementation matches independent Python oracle results with tolerance <= 0.01")
  void testJavaAndPythonOracleParity() throws Exception {
    File oracleJsonFile = new File("docs/paper/results/transactional-oracle-results.json");
    assertTrue(oracleJsonFile.exists(), "Oracle results JSON must exist at docs/paper/results/transactional-oracle-results.json");

    JsonNode oracleRoot = mapper.readTree(oracleJsonFile);
    JsonNode scenariosNode = oracleRoot.get("scenarios");
    assertNotNull(scenariosNode, "Scenarios node must not be null");

    Map<String, JsonNode> oracleByScenario = new HashMap<>();
    for (JsonNode s : scenariosNode) {
      oracleByScenario.put(s.get("scenario_id").asText(), s);
    }

    File fixturesDir = new File("docs/paper/fixtures");
    File[] fixtureFiles = fixturesDir.listFiles((dir, name) -> name.startsWith("P") && name.endsWith(".json"));
    assertNotNull(fixtureFiles, "Fixture files array must not be null");
    assertTrue(fixtureFiles.length >= 10, "At least 10 fixture files expected (P0-P9)");

    for (File ff : fixtureFiles) {
      JsonNode content = mapper.readTree(ff);
      if (content.isArray()) {
        for (JsonNode item : content) {
          verifyScenario(item, oracleByScenario);
        }
      } else {
        verifyScenario(content, oracleByScenario);
      }
    }
  }

  private void verifyScenario(JsonNode scenarioNode, Map<String, JsonNode> oracleByScenario) {
    String scenarioId = scenarioNode.get("scenario_id").asText();
    JsonNode oracle = oracleByScenario.get(scenarioId);
    assertNotNull(oracle, "Oracle scenario must exist for " + scenarioId);

    LocalDate cutoff = LocalDate.parse(scenarioNode.get("cutoff_date").asText());

    // 1. Convert events
    List<CommercialHistoryEvent> events = new ArrayList<>();
    for (JsonNode ev : scenarioNode.get("events")) {
      String type = ev.get("type").asText();
      events.add(new CommercialHistoryEvent(
          UUID.randomUUID().toString(),
          type,
          LocalDate.parse(ev.get("date").asText()),
          new BigDecimal(ev.get("amount").asText()),
          "PEN",
          TransactionalFeatureService.NATURE_OBSERVED_PURCHASES,
          ev.get("external_id").asText()));
    }

    // 2. Feature extraction
    TransactionalFeatureProfile profile = TransactionalFeatureService.calculate(events, cutoff, 90);

    assertEquals(oracle.get("valid_purchases").asInt(), profile.validPurchases(), "validPurchases parity for " + scenarioId);
    assertEquals(oracle.get("distinct_purchase_days").asInt(), profile.distinctPurchaseDays(), "distinctDays parity for " + scenarioId);
    assertBigDecimalEquals(oracle.get("frequency_30d").asText(), profile.purchaseFrequencyPer30d(), 0.0001, "frequency parity for " + scenarioId);
    assertBigDecimalEquals(oracle.get("average_ticket").asText(), profile.averageTicket(), 0.01, "avgTicket parity for " + scenarioId);
    assertBigDecimalEquals(oracle.get("ticket_cv").asText(), profile.ticketCv(), 0.0001, "ticketCv parity for " + scenarioId);
    assertBigDecimalEquals(oracle.get("gap_cv").asText(), profile.gapCv(), 0.0001, "gapCv parity for " + scenarioId);
    assertBigDecimalEquals(oracle.get("return_rate").asText(), profile.returnRate(), 0.0001, "returnRate parity for " + scenarioId);
    assertBigDecimalEquals(oracle.get("cancellation_rate").asText(), profile.cancellationRate(), 0.0001, "cancellationRate parity for " + scenarioId);
    assertBigDecimalEquals(oracle.get("recent_trend_ratio").asText(), profile.recentTrendRatio(), 0.0001, "trendRatio parity for " + scenarioId);

    if (oracle.get("relationship_days").asText().isEmpty()) {
      assertNull(profile.observedRelationshipDays(), "relationshipDays should be null for " + scenarioId);
    } else {
      assertEquals(oracle.get("relationship_days").asInt(), profile.observedRelationshipDays(), "relationshipDays parity for " + scenarioId);
    }

    // 3. Scoring policy
    TransactionalScoringPolicyV2.ScoringResult scoring = TransactionalScoringPolicyV2.evaluate(profile);

    assertBigDecimalEquals(oracle.get("frequency_score").asText(), scoring.subScores().frequencyScore(), 0.01, "sf parity for " + scenarioId);
    assertBigDecimalEquals(oracle.get("recurrence_score").asText(), scoring.subScores().recurrenceScore(), 0.01, "sr parity for " + scenarioId);
    assertBigDecimalEquals(oracle.get("ticket_stability_score").asText(), scoring.subScores().ticketStabilityScore(), 0.01, "st parity for " + scenarioId);
    assertBigDecimalEquals(oracle.get("return_score").asText(), scoring.subScores().returnScore(), 0.01, "sd parity for " + scenarioId);
    assertBigDecimalEquals(oracle.get("cancellation_score").asText(), scoring.subScores().cancellationScore(), 0.01, "sc parity for " + scenarioId);
    assertBigDecimalEquals(oracle.get("relationship_age_score").asText(), scoring.subScores().relationshipAgeScore(), 0.01, "sa parity for " + scenarioId);

    if (oracle.get("transactional_score").asText().isEmpty()) {
      assertNull(scoring.transactionalScore(), "TS should be null for " + scenarioId);
    } else {
      assertBigDecimalEquals(oracle.get("transactional_score").asText(), scoring.transactionalScore(), 0.01, "TS parity for " + scenarioId);
    }

    // 4. Capacity & Credit Behavior
    JsonNode capNode = scenarioNode.get("capacity");
    BigDecimal income = new BigDecimal(capNode.get("income").asText());
    BigDecimal opCosts = new BigDecimal(capNode.get("operatingCosts").asText());
    BigDecimal hhCosts = new BigDecimal(capNode.get("householdCosts").asText());
    BigDecimal debt = new BigDecimal(capNode.get("externalDebt").asText());
    BigDecimal inst = new BigDecimal(capNode.get("installment").asText());
    BigDecimal netCash = income.subtract(opCosts).subtract(hhCosts).subtract(debt);
    BigDecimal coverage = netCash.divide(inst, 2, RoundingMode.HALF_UP);

    assertBigDecimalEquals(oracle.get("capacity_coverage").asText(), coverage, 0.01, "coverage parity for " + scenarioId);

    JsonNode credNode = scenarioNode.get("credit_behavior");
    int matured = credNode.has("matured_installments") ? credNode.get("matured_installments").asInt() : 0;
    int onTime = credNode.has("on_time_installments") ? credNode.get("on_time_installments").asInt() : 0;
    int maxDpd = credNode.has("max_dpd") ? credNode.get("max_dpd").asInt() : 0;

    List<CreditBehaviorFeatureService.MaturedInstallment> maturedList = new ArrayList<>();
    for (int i = 0; i < matured; i++) {
      int dpd = (i < onTime) ? 0 : maxDpd;
      maturedList.add(new CreditBehaviorFeatureService.MaturedInstallment(
          "cred-" + i,
          i + 1,
          cutoff.minusDays(30L * (matured - i)),
          cutoff.minusDays(30L * (matured - i)),
          dpd));
    }

    CreditBehaviorProfile cbProfile = CreditBehaviorFeatureService.calculate(matured > 0 ? 1 : 0, maturedList);
    BigDecimal cbs = CreditBehaviorFeatureService.calculateScore(cbProfile);

    if (oracle.get("credit_behavior_score").asText().isEmpty()) {
      assertNull(cbs, "CBS should be null for " + scenarioId);
    } else {
      assertBigDecimalEquals(oracle.get("credit_behavior_score").asText(), cbs, 0.01, "CBS parity for " + scenarioId);
    }

    // 5. RiskEngineV2 recommendation check
    var period = new RiskEngine.Period(
        1,
        income,
        opCosts,
        hhCosts,
        debt,
        "SIM-EVID-TEST",
        RiskEngine.Nature.DECLARADO);

    var terms = new FinancialEngine.Terms("PEN", inst, BigDecimal.ZERO, cutoff, List.of(cutoff.plusDays(30)), BigDecimal.ZERO, BigDecimal.ZERO);
    FinancialEngine.Schedule schedule = FinancialEngine.simulate(terms);

    var finInput = new RiskEngine.Input(
        schedule,
        List.of(period),
        RiskEngine.IdentityCheck.VERIFICADO_SIMULACION,
        RiskEngine.FraudCheck.SIN_ALERTAS_SIMULACION,
        "ref-id", "ref-fraud",
        true, List.of(),
        new BigDecimal("10000.00"), new BigDecimal("10000.00"), List.of(BigDecimal.ZERO),
        0, cutoff);

    var txInfo = new RiskEngineV2.TransactionalInfo(
        scoring.transactionalScore(),
        scoring.sufficientEvidence(),
        Map.of(),
        Map.of());

    var cbInfo = new RiskEngineV2.CreditBehaviorInfo(
        cbs,
        cbProfile.sufficientEvidence(),
        Map.of());

    var v2Input = new RiskEngineV2.Input(finInput, txInfo, cbInfo, Map.of());
    var v2Result = RiskEngineV2.evaluate(v2Input);

    assertEquals(oracle.get("recommendation").asText(), v2Result.recommendation(), "Recommendation parity for " + scenarioId);
    assertEquals(oracle.get("approvable").asBoolean(), v2Result.approvable(), "Approvable parity for " + scenarioId);
  }

  private void assertBigDecimalEquals(String expectedStr, BigDecimal actual, double delta, String message) {
    if (expectedStr == null || expectedStr.isEmpty()) {
      assertNull(actual, message + " should be null");
      return;
    }
    assertNotNull(actual, message + " must not be null");
    double exp = Double.parseDouble(expectedStr);
    double act = actual.doubleValue();
    assertEquals(exp, act, delta, message);
  }
}
