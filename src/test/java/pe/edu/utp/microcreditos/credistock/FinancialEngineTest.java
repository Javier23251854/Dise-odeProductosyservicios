package pe.edu.utp.microcreditos.credistock;

import static org.junit.jupiter.api.Assertions.*;

import java.math.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import pe.edu.utp.microcreditos.credistock.finance.*;
import tools.jackson.databind.json.JsonMapper;

class FinancialEngineTest {
  final JsonMapper json = JsonMapper.builder().findAndAddModules().build();

  FinancialEngine.Terms terms(String p, String tea, List<LocalDate> dates) {
    return new FinancialEngine.Terms(
        "PEN",
        new BigDecimal(p),
        new BigDecimal(tea),
        LocalDate.of(2024, 1, 31),
        dates,
        BigDecimal.ZERO,
        BigDecimal.ZERO);
  }

  @Test
  void independentPythonOracleMatchesEveryCentAndTcea() throws Exception {
    var file = json.readTree(Files.readString(Path.of("docs/bloque5/financial-oracle.json")));
    for (var c : file.path("cases")) {
      var actual =
          FinancialEngine.simulate(json.treeToValue(c.path("terms"), FinancialEngine.Terms.class));
      assertEquals(
          0,
          actual
              .regularDebtPayment()
              .compareTo(new BigDecimal(c.path("expected").path("regularDebtPayment").asString())),
          c.path("name").asString());
      assertTrue(
          actual
                  .tcea()
                  .annual()
                  .subtract(new BigDecimal(c.path("expected").path("tcea").asString()))
                  .abs()
                  .compareTo(new BigDecimal("1E-20"))
              < 0);
      assertTrue(actual.tcea().presentValueResidual().abs().compareTo(new BigDecimal("1E-20")) < 0);
      int i = 0;
      for (var row : actual.installments()) {
        var expected = c.path("expected").path("installments").get(i++);
        var a = json.valueToTree(row);
        for (String k : List.of("principal", "interest", "payment", "cost", "closingPrincipal"))
          assertEquals(
              0,
              new BigDecimal(expected.path(k).asString()).compareTo(a.path(k).decimalValue()),
              c.path("name").asString() + " " + k);
      }
      assertEquals(
          0,
          actual
              .terms()
              .principal()
              .compareTo(
                  actual.installments().stream()
                      .map(FinancialEngine.Installment::principal)
                      .reduce(BigDecimal.ZERO, BigDecimal::add)));
      assertEquals(
          0,
          actual
              .totalOutflow()
              .compareTo(
                  actual.terms().principal().add(actual.totalInterest()).add(actual.totalCosts())));
    }
  }

  @Test
  void duplicateAndReversedDatesAreRejected() {
    var d = LocalDate.of(2024, 2, 29);
    assertThrows(
        SecurityFault.class, () -> FinancialEngine.simulate(terms("1000", "0", List.of(d, d))));
    assertThrows(
        SecurityFault.class,
        () -> FinancialEngine.simulate(terms("1000", "0", List.of(d, LocalDate.of(2024, 2, 1)))));
  }

  @Test
  void invalidCurrencyRatePrecisionAndNetAreRejected() {
    var dates = List.of(LocalDate.of(2024, 2, 29));
    for (String r : List.of("-0.01", "1.01", "0.1234567890123"))
      assertThrows(SecurityFault.class, () -> FinancialEngine.simulate(terms("1000", r, dates)));
    assertThrows(
        SecurityFault.class, () -> FinancialEngine.simulate(terms("1000.001", "0", dates)));
    assertThrows(
        SecurityFault.class,
        () ->
            FinancialEngine.simulate(
                new FinancialEngine.Terms(
                    "USD",
                    BigDecimal.TEN,
                    BigDecimal.ZERO,
                    LocalDate.of(2024, 1, 1),
                    dates,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO)));
    assertThrows(
        SecurityFault.class,
        () ->
            FinancialEngine.simulate(
                new FinancialEngine.Terms(
                    "PEN",
                    BigDecimal.TEN,
                    BigDecimal.ZERO,
                    LocalDate.of(2024, 1, 1),
                    dates,
                    BigDecimal.TEN,
                    BigDecimal.ZERO)));
  }

  @Test
  void rejectsPrematureClosureAndNegativeAmortization() {
    assertThrows(
        SecurityFault.class,
        () ->
            FinancialEngine.simulate(
                terms("0.01", "0", List.of(LocalDate.of(2024, 2, 29), LocalDate.of(2024, 3, 31)))));
    assertThrows(
        SecurityFault.class,
        () ->
            FinancialEngine.simulate(
                terms(
                    "1000",
                    "1",
                    List.of(
                        LocalDate.of(2030, 1, 1),
                        LocalDate.of(2030, 1, 2),
                        LocalDate.of(2030, 1, 3)))));
  }

  @Test
  void liquidationExcludesFutureInterestAndHonorsPaidBoundary() {
    var schedule =
        FinancialEngine.simulate(terms("1000", ".12", List.of(LocalDate.of(2025, 1, 25))));
    var initial = FinancialContracts.liquidate(schedule, 0, LocalDate.of(2024, 1, 31));
    assertEquals(new BigDecimal("1000.00"), initial.total());
    var due = FinancialContracts.liquidate(schedule, 0, LocalDate.of(2025, 1, 25));
    assertEquals(new BigDecimal("1120.00"), due.total());
    assertThrows(
        SecurityFault.class,
        () -> FinancialContracts.liquidate(schedule, 0, LocalDate.of(2025, 1, 26)));
    assertEquals(
        new BigDecimal("0.00"),
        FinancialContracts.liquidate(schedule, 1, LocalDate.of(2025, 1, 25)).total());
    assertThrows(
        SecurityFault.class,
        () -> FinancialContracts.liquidate(schedule, 1, LocalDate.of(2024, 1, 31)));
  }

  @Test
  void allocationConservesMoneyAndRejectsNegativeOrUnexplainedAmounts() {
    var a =
        new FinancialContracts.Allocation(
            FinancialRequests.Component.PRINCIPAL, new BigDecimal("80"));
    assertEquals(
        new BigDecimal("20.00"),
        new FinancialContracts.PaymentDistribution(
                new BigDecimal("100"), List.of(a), new BigDecimal("20"))
            .remainder());
    assertThrows(
        SecurityFault.class,
        () ->
            new FinancialContracts.PaymentDistribution(
                new BigDecimal("100"), List.of(a), new BigDecimal("19.99")));
    assertThrows(
        SecurityFault.class,
        () ->
            new FinancialContracts.PaymentDistribution(
                new BigDecimal("100"), List.of(a), new BigDecimal("-1")));
  }
}
