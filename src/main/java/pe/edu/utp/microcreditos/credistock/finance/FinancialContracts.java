package pe.edu.utp.microcreditos.credistock.finance;

import static pe.edu.utp.microcreditos.credistock.finance.FinancialEngine.*;

import java.math.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Value contracts for B07-B09. No bank adapter or real payment application is implemented here. */
public final class FinancialContracts {
  private FinancialContracts() {}

  public record Allocation(FinancialRequests.Component component, BigDecimal amount) {}

  public record PaymentDistribution(
      BigDecimal received, List<Allocation> allocations, BigDecimal remainder) {
    public PaymentDistribution {
      received = amount(received, true);
      remainder = amount(remainder, false);
      require(allocations != null && allocations.size() <= 120, "Asignaciones inválidas");
      allocations = List.copyOf(allocations);
      BigDecimal sum = remainder;
      for (var a : allocations) {
        require(a != null && a.component() != null, "Componente faltante");
        sum = sum.add(amount(a.amount(), true));
      }
      require(sum.compareTo(received) == 0, "Imputaciones + remanente deben igualar el pago");
    }
  }

  public record Liquidation(
      String mode,
      String policyId,
      int assumedPaidThrough,
      LocalDate date,
      BigDecimal principal,
      BigDecimal accruedInterest,
      BigDecimal dueCost,
      BigDecimal total,
      String assumption) {}

  public static Liquidation liquidate(Schedule schedule, int paidThrough, LocalDate date) {
    var rows = schedule.installments();
    require(paidThrough >= 0 && paidThrough <= rows.size() && date != null, "Corte inválido");
    LocalDate previous =
        paidThrough == 0 ? schedule.terms().startDate() : rows.get(paidThrough - 1).dueDate();
    require(!date.isBefore(previous), "Corte anterior al último pago supuesto");
    if (paidThrough == rows.size())
      return new Liquidation(
          "SIMULACION",
          POLICY,
          paidThrough,
          date,
          ZERO,
          ZERO,
          ZERO,
          ZERO,
          "Se suponen pagadas todas las cuotas; no consulta pagos reales");
    var next = rows.get(paidThrough);
    require(!date.isAfter(next.dueDate()), "Escenario vencido requiere motor de pagos y mora B09");
    var principal = next.openingPrincipal();
    var interest =
        money(
            principal.multiply(
                dailyFactor(schedule.terms().tea())
                    .pow((int) ChronoUnit.DAYS.between(previous, date), MC)
                    .subtract(ONE, MC),
                MC));
    var cost = date.equals(next.dueDate()) ? next.cost() : ZERO;
    return new Liquidation(
        "SIMULACION",
        POLICY,
        paidThrough,
        date,
        principal,
        interest,
        cost,
        principal.add(interest).add(cost),
        "Cuotas anteriores completas y puntuales; sin mora; excluye interés y cargos futuros;"
            + " costos iniciales ya pagados. No es constancia de cancelación");
  }
}
