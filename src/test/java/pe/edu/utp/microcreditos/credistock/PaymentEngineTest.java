package pe.edu.utp.microcreditos.credistock;

import static org.junit.jupiter.api.Assertions.*;

import java.math.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import pe.edu.utp.microcreditos.credistock.finance.FinancialEngine;
import pe.edu.utp.microcreditos.credistock.servicing.ServicingEngine;

class PaymentEngineTest {
  final LocalDate start = LocalDate.of(2024, 2, 1);

  BigDecimal b(String n) { return new BigDecimal(n); }

  FinancialEngine.Schedule schedule(String tea, int... days) {
    return FinancialEngine.simulate(
        new FinancialEngine.Terms("PEN", b("1000"), b(tea), start,
            Arrays.stream(days).mapToObj(start::plusDays).toList(), b("0"), b("0")));
  }

  ServicingEngine.Payment pay(String id, String amount, int day, String choice) {
    return new ServicingEngine.Payment(id, b(amount), start.plusDays(day), choice, 1);
  }

  ServicingEngine.Position position(FinancialEngine.Schedule s, List<ServicingEngine.Payment> pays, int day) {
    return ServicingEngine.calculateWithPayments(s, List.of(), pays, b("0.12"), start.plusDays(day));
  }

  void equal(String expected, BigDecimal actual) {
    assertEquals(0, b(expected).compareTo(actual), actual.toString());
  }

  @Test
  void testT05PayOnlyMoraLeavesCapitalIntact() {
    var p = position(schedule("0", 30), List.of(pay("1", "3.33", 40, "NORMAL")), 40);
    equal("1000", p.principal());
    equal("1000", p.overduePrincipal());
    var alloc = p.appliedPayments().getFirst();
    equal("3.33", alloc.moraApplied());
    equal("0", alloc.capitalApplied());
    equal("0", alloc.remainder());
    equal("0", p.lateInterest());
  }

  @Test
  void testT03MoraByTranches() {
    var p = position(schedule("0", 30), List.of(pay("1", "401.67", 35, "NORMAL")), 40);
    equal("600", p.principal());
    var alloc = p.appliedPayments().getFirst();
    equal("1.67", alloc.moraApplied());
    equal("400.00", alloc.capitalApplied());
    equal("1.00", p.lateInterest());
  }

  @Test
  void testT14AdvanceInstallments() {
    var p = position(schedule("0", 30, 60), List.of(pay("1", "500", 15, "ADELANTO")), 20);
    var alloc = p.appliedPayments().getFirst();
    equal("500", alloc.capitalApplied());
    equal("0", p.principalSchedule().get(0).adjustedPrincipal());
    equal("500", p.principalSchedule().get(1).adjustedPrincipal());
    equal("500", p.principal());
  }
}
