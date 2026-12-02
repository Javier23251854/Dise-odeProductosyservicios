package pe.edu.utp.microcreditos.credistock;

import static org.junit.jupiter.api.Assertions.*;

import java.math.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import pe.edu.utp.microcreditos.credistock.finance.FinancialEngine;
import pe.edu.utp.microcreditos.credistock.servicing.ServicingEngine;

class ServicingEnginePaymentTest {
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
            Arrays.stream(days).mapToObj(d -> start.plusDays(d)).toList(),
            b("0"),
            b("0")));
  }

  void equal(String expected, BigDecimal actual) {
    assertEquals(b(expected), actual.setScale(2, RoundingMode.HALF_UP));
  }

  @Test
  void paymentAppliesToMoraThenInterestThenCapital() {
    var sch = schedule("0.15", 30, 60, 90);
    var asOf = start.plusDays(40); // Mora de 10 dias en la primera cuota
    
    // Pago de 100
    var pay = new ServicingEngine.Payment("p1", b("100"), start.plusDays(40), "NORMAL", 100);
    
    var pos = ServicingEngine.calculateWithPayments(sch, List.of(), List.of(pay), b("0.10"), asOf);
    
    // El pago debe aplicarse primero a mora, luego a interés del periodo, y el resto a capital
    assertEquals(1, pos.appliedPayments().size());
    var alloc = pos.appliedPayments().get(0);
    
    assertTrue(alloc.moraApplied().signum() >= 0);
    assertTrue(alloc.interestApplied().signum() > 0);
    assertTrue(alloc.capitalApplied().signum() > 0);
    equal("0.00", alloc.remainder());
  }

  @Test
  void prepaymentReducesFutureInstallmentsProperly() {
    var sch = schedule("0.15", 30, 60, 90);
    var asOf = start.plusDays(10);
    
    // Pago adelantado de 500 (prepago plazo)
    var pay = new ServicingEngine.Payment("p2", b("500"), start.plusDays(10), "PREPAGO_PLAZO", 100);
    var pos = ServicingEngine.calculateWithPayments(sch, List.of(), List.of(pay), b("0.10"), asOf);
    
    // En PREPAGO_PLAZO se reduce de las ultimas cuotas
    assertEquals(1, pos.appliedPayments().size());
    var alloc = pos.appliedPayments().get(0);
    equal("0.00", alloc.remainder());
    
    // La ultima cuota deberia ser casi cero, ya que se le aplico el capital restante
    assertTrue(pos.principalSchedule().get(2).adjustedPrincipal().compareTo(sch.installments().get(2).principal()) < 0);
  }
}
