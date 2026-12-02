package pe.edu.utp.microcreditos.credistock;

import static org.junit.jupiter.api.Assertions.*;

import java.math.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import pe.edu.utp.microcreditos.credistock.finance.*;
import pe.edu.utp.microcreditos.credistock.risk.*;

class RiskEngineTest {
  RiskEngine.Input in(
      BigDecimal cash,
      BigDecimal debt,
      RiskEngine.IdentityCheck identity,
      RiskEngine.FraudCheck fraud) {
    var schedule =
        FinancialEngine.simulate(
            new FinancialEngine.Terms(
                "PEN",
                new BigDecimal("100"),
                BigDecimal.ZERO,
                LocalDate.of(2026, 9, 9),
                List.of(LocalDate.of(2026, 10, 9)),
                BigDecimal.ZERO,
                BigDecimal.ZERO));
    var p =
        new RiskEngine.Period(
            1,
            cash,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            "SIM-CAJA",
            RiskEngine.Nature.ESTIMADO);
    return new RiskEngine.Input(
        schedule,
        List.of(p),
        identity,
        fraud,
        "SIM-IDENTIDAD",
        "SIM-FRAUDE",
        true,
        List.of(),
        new BigDecimal("1000"),
        new BigDecimal("1000"),
        List.of(debt),
        0,
        LocalDate.of(2026, 9, 9));
  }

  RiskEngine.Result result(String cash, String debt) {
    return RiskEngine.evaluate(
        in(
            new BigDecimal(cash),
            new BigDecimal(debt),
            RiskEngine.IdentityCheck.VERIFICADO_SIMULACION,
            RiskEngine.FraudCheck.SIN_ALERTAS_SIMULACION));
  }

  @Test
  void manualBoundaryUsesCompleteInstallmentAndExperimentalFloor() {
    var r = result("125", "0");
    assertTrue(r.approvable());
    assertEquals(62, r.experimentalScore());
    assertEquals(0, new BigDecimal("1.25").compareTo(r.minimumCoverage()));
    assertFalse(result("124.99", "0").approvable());
  }

  @Test
  void commitmentsAreAddedToDebtServiceNotSubtractedTwice() {
    var r = result("125", "100");
    assertEquals(0, new BigDecimal("0.625").compareTo(r.minimumCoverage()));
    assertFalse(r.approvable());
    assertEquals(0, new BigDecimal("125").compareTo(r.periods().getFirst().netCash()));
  }

  @Test
  void absentCashNeverBecomesZeroOrBadCredit() {
    var r =
        RiskEngine.evaluate(
            in(
                null,
                BigDecimal.ZERO,
                RiskEngine.IdentityCheck.VERIFICADO_SIMULACION,
                RiskEngine.FraudCheck.SIN_ALERTAS_SIMULACION));
    assertEquals("OBSERVAR_DATOS", r.recommendation());
    assertNull(r.experimentalScore());
    assertNull(r.minimumCoverage());
    assertNull(r.periods().getFirst().netCash());
  }

  @Test
  void identityIsGateNotScoreBonus() {
    var good = result("150", "0");
    var pending =
        RiskEngine.evaluate(
            in(
                new BigDecimal("150"),
                BigDecimal.ZERO,
                RiskEngine.IdentityCheck.PENDIENTE,
                RiskEngine.FraudCheck.SIN_ALERTAS_SIMULACION));
    assertEquals(good.experimentalScore(), pending.experimentalScore());
    assertFalse(pending.approvable());
  }

  @Test
  void technicalFailureAndFraudAlertAreNotAutomaticRejection() {
    var r =
        RiskEngine.evaluate(
            in(
                new BigDecimal("150"),
                BigDecimal.ZERO,
                RiskEngine.IdentityCheck.FALLO_TECNICO,
                RiskEngine.FraudCheck.ALERTA));
    assertEquals("OBSERVAR_TECNICA", r.recommendation());
    assertFalse(r.approvable());
  }

  @Test
  void zeroHistoryIsExplicitButNeverFabricatesSales() {
    var r = result("150", "0");
    assertTrue(r.reasons().contains("SIN_HECHOS_COMERCIALES_EN_VENTANA_NO_EQUIVALE_A_CERO_VENTAS"));
    assertTrue(r.approvable());
  }
}
