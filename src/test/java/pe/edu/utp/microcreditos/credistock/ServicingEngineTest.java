package pe.edu.utp.microcreditos.credistock;

import static org.junit.jupiter.api.Assertions.*;

import java.math.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import pe.edu.utp.microcreditos.credistock.finance.FinancialEngine;
import pe.edu.utp.microcreditos.credistock.servicing.ServicingEngine;

class ServicingEngineTest {
  final LocalDate start = LocalDate.of(2024, 2, 1);

  BigDecimal b(String n) {
    return new BigDecimal(n);
  }

  FinancialEngine.Schedule schedule(String tea, int... days) {
    return FinancialEngine.simulate(
        new FinancialEngine.Terms(
            "PEN",
            b("1000"),
            b(tea),
            start,
            Arrays.stream(days).mapToObj(start::plusDays).toList(),
            b("0"),
            b("0")));
  }

  ServicingEngine.Adjustment a(String id, String delta, int day, String reversal, long sequence) {
    return new ServicingEngine.Adjustment(id, b(delta), start.plusDays(day), reversal, sequence);
  }

  ServicingEngine.Position position(
      FinancialEngine.Schedule s, List<ServicingEngine.Adjustment> changes, int day) {
    return ServicingEngine.calculate(s, changes, b("0.12"), start.plusDays(day));
  }

  void equal(String expected, BigDecimal actual) {
    assertEquals(0, b(expected).compareTo(actual), actual.toString());
  }

  @Test
  void dueDateHasNoLateDayAndFollowingDayHasExactlyOne() {
    var s = schedule("0", 30);
    equal("0", position(s, List.of(), 30).lateInterest());
    equal("0.33", position(s, List.of(), 31).lateInterest());
    assertEquals(1, position(s, List.of(), 31).daysPastDue());
  }

  @Test
  void tenDaysOfOverduePrincipalNeverCapitalizes() {
    var p = position(schedule("0", 30), List.of(), 40);
    equal("1000", p.principal());
    equal("3.33", p.lateInterest());
    equal("1003.33", p.total());
  }

  @Test
  void adjustmentSplitsLateInterestByActualDate() {
    var p = position(schedule("0", 30), List.of(a("a", "-600", 35, null, 1)), 40);
    equal("400", p.principal());
    equal("2.33", p.lateInterest());
    assertEquals(3, p.segments().size());
  }

  @Test
  void pastDueCapitalIsNotAutomaticallyAmortized() {
    var p = position(schedule("0", 30, 60), List.of(), 70);
    equal("1000", p.principal());
    equal("8.33", p.lateInterest());
    equal("1000", p.overduePrincipal());
  }

  @Test
  void leapDayUsesActualDays() {
    var p = position(schedule("0", 27), List.of(), 29);
    equal("0.67", p.lateInterest());
    assertEquals(LocalDate.of(2024, 3, 1), p.asOf());
  }

  @Test
  void interestReusesB05FactorForOneWholePeriod() {
    var s = schedule("0.12", 360);
    var p = position(s, List.of(), 360);
    equal("120", p.earnedInterest());
    equal(s.totalInterest().toPlainString(), p.earnedInterest());
    equal("1000", p.principal());
  }

  @Test
  void sameDateReductionsAndPartialReversalsRestoreOriginalAllocation() {
    var changes = List.of(a("a", "-300", 0, null, 1), a("b", "100", 0, "a", 2));
    var p = position(schedule("0", 30, 60, 90), changes, 0);
    equal("800", p.principal());
    equal(
        "800",
        p.principalSchedule().stream()
            .map(ServicingEngine.PrincipalRow::adjustedPrincipal)
            .reduce(b("0"), BigDecimal::add));
  }

  @Test
  void reductionCuresOldestDueBeforeFuturePrincipal() {
    var p = position(schedule("0", 30, 60), List.of(a("a", "-600", 35, null, 1)), 40);
    equal("0", p.principalSchedule().get(0).adjustedPrincipal());
    equal("400", p.principalSchedule().get(1).adjustedPrincipal());
    equal("0", p.overduePrincipal());
  }

  @Test
  void futureAdjustmentDoesNotAffectEarlierCut() {
    var p = position(schedule("0", 30), List.of(a("a", "-300", 20, null, 1)), 10);
    equal("1000", p.principal());
    assertTrue(p.appliedAdjustments().isEmpty());
  }

  @Test
  void invalidReversalAndOversizedAdjustmentAreRejected() {
    var s = schedule("0", 30);
    assertThrows(SecurityFault.class, () -> position(s, List.of(a("a", "-1001", 1, null, 1)), 10));
    assertThrows(
        SecurityFault.class, () -> position(s, List.of(a("a", "100", 1, "missing", 1)), 10));
    assertThrows(
        SecurityFault.class,
        () -> position(s, List.of(a("a", "-300", 1, null, 1), a("b", "301", 2, "a", 2)), 10));
  }

  @Test
  void totalReductionLeavesEarnedInterestAndDoesNotInventClosure() {
    var p = position(schedule("0.12", 360), List.of(a("a", "-1000", 180, null, 1)), 360);
    equal("0", p.principal());
    equal("58.30", p.earnedInterest());
    assertNotEquals("SIN_SALDO_SIMULADO", p.state());
  }

  @Test
  void feesAreExplicitlyOutsideFirstServicingStage() {
    var s =
        FinancialEngine.simulate(
            new FinancialEngine.Terms(
                "PEN", b("1000"), b("0"), start, List.of(start.plusDays(30)), b("0"), b("1")));
    assertThrows(SecurityFault.class, () -> position(s, List.of(), 30));
  }

  @Test
  void acceptanceV03UsesOneThousandThenSixHundredForFiveDaysEach() {
    var p = position(schedule("0", 30), List.of(a("v03", "-400", 35, null, 1)), 40);
    equal("600", p.principal());
    equal("2.67", p.lateInterest());
  }
}
