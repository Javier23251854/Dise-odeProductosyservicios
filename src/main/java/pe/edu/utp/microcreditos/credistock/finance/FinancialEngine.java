package pe.edu.utp.microcreditos.credistock.finance;

import java.math.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import pe.edu.utp.microcreditos.credistock.SecurityFault;

/** Pure, versioned simulation. Never posts obligations, payments or arrears. */
public final class FinancialEngine {
  private FinancialEngine() {}

  public static final String POLICY = "CS-FIN-SIM-1";
  static final MathContext MC = MathContext.DECIMAL128;
  static final BigDecimal ZERO = new BigDecimal("0.00"), ONE = BigDecimal.ONE;

  public record Terms(
      String currency,
      BigDecimal principal,
      BigDecimal tea,
      LocalDate startDate,
      List<LocalDate> dueDates,
      BigDecimal upfrontCost,
      BigDecimal installmentCost) {}

  public record Installment(
      int number,
      LocalDate dueDate,
      int days,
      BigDecimal openingPrincipal,
      BigDecimal principal,
      BigDecimal interest,
      BigDecimal cost,
      BigDecimal payment,
      BigDecimal closingPrincipal) {}

  public record Rate(BigDecimal annual, BigDecimal presentValueResidual) {}

  public record Schedule(
      String policyId,
      String mode,
      String dayCount,
      String rounding,
      Terms terms,
      BigDecimal netBenefit,
      BigDecimal regularDebtPayment,
      BigDecimal totalInterest,
      BigDecimal totalCosts,
      BigDecimal totalInstallments,
      BigDecimal totalOutflow,
      Rate tcea,
      List<Installment> installments) {}

  public static BigDecimal money(BigDecimal n) {
    return n.setScale(2, RoundingMode.HALF_UP);
  }

  static void require(boolean ok, String message) {
    if (!ok) throw new SecurityFault(422, message);
  }

  static BigDecimal amount(BigDecimal n, boolean positive) {
    require(
        n != null
            && n.scale() <= 2
            && n.compareTo(new BigDecimal("1000000")) <= 0
            && (positive ? n.signum() > 0 : n.signum() >= 0),
        "Importe fuera del dominio de simulación (hasta 1 000 000, dos decimales)");
    return money(n);
  }

  public static Terms normalize(Terms t) {
    require(t != null && "PEN".equals(t.currency()), "La política de simulación utiliza PEN");
    var p = amount(t.principal(), true);
    var up = amount(t.upfrontCost(), false);
    var cost = amount(t.installmentCost(), false);
    require(up.compareTo(p) < 0, "El beneficio neto debe ser positivo");
    require(
        t.tea() != null
            && t.tea().signum() >= 0
            && t.tea().compareTo(ONE) <= 0
            && t.tea().scale() <= 12,
        "TEA decimal entre 0 y 1, hasta 12 decimales; límite técnico, no tarifario");
    require(
        t.startDate() != null && t.startDate().getYear() >= 2000 && t.startDate().getYear() <= 2100,
        "Fecha inicial entre los años 2000 y 2100");
    require(
        t.dueDates() != null && !t.dueDates().isEmpty() && t.dueDates().size() <= 120,
        "Entre 1 y 120 vencimientos explícitos");
    LocalDate prev = t.startDate();
    for (var date : t.dueDates()) {
      require(
          date != null
              && date.isAfter(prev)
              && ChronoUnit.DAYS.between(t.startDate(), date) <= 3653,
          "Vencimientos estrictamente crecientes, posteriores al inicio y dentro de 3653 días");
      prev = date;
    }
    return new Terms(
        "PEN", p, t.tea().stripTrailingZeros(), t.startDate(), List.copyOf(t.dueDates()), up, cost);
  }

  // Newton's 360th root, bounded domain [1,2]. Binary floating point supplies only an initial
  // guess.
  public static BigDecimal dailyFactor(BigDecimal tea) {
    if (tea.signum() == 0) return ONE;
    var base = ONE.add(tea, MC);
    var x = BigDecimal.valueOf(StrictMath.pow(base.doubleValue(), 1.0 / 360));
    for (int n = 0; n < 80; n++) {
      var next =
          x.multiply(BigDecimal.valueOf(359), MC)
              .add(base.divide(x.pow(359, MC), MC), MC)
              .divide(BigDecimal.valueOf(360), MC);
      if (next.subtract(x).abs().compareTo(new BigDecimal("1E-32")) <= 0) return next;
      x = next;
    }
    throw new IllegalStateException("No converge el factor diario");
  }

  public static Schedule simulate(Terms input) {
    Terms t = normalize(input);
    var daily = dailyFactor(t.tea());
    var pv = BigDecimal.ZERO;
    for (var d : t.dueDates())
      pv =
          pv.add(
              ONE.divide(daily.pow((int) ChronoUnit.DAYS.between(t.startDate(), d), MC), MC), MC);
    var regular = money(t.principal().divide(pv, MC));
    var balance = t.principal();
    var totalInterest = ZERO;
    var totalPayments = ZERO;
    var rows = new ArrayList<Installment>();
    LocalDate previous = t.startDate();
    for (int n = 0; n < t.dueDates().size(); n++) {
      var date = t.dueDates().get(n);
      int days = (int) ChronoUnit.DAYS.between(previous, date);
      var interest = money(balance.multiply(daily.pow(days, MC).subtract(ONE, MC), MC));
      var capital = n == t.dueDates().size() - 1 ? balance : regular.subtract(interest);
      require(
          capital.signum() > 0 && (n == t.dueDates().size() - 1 || capital.compareTo(balance) < 0),
          "Fechas o importe incompatibles con cuota nivelada: amortización no positiva o cierre"
              + " prematuro; cambie plazo/importe");
      var closing = balance.subtract(capital);
      var payment = capital.add(interest).add(t.installmentCost());
      rows.add(
          new Installment(
              n + 1,
              date,
              days,
              balance,
              capital,
              interest,
              t.installmentCost(),
              payment,
              closing));
      totalInterest = totalInterest.add(interest);
      totalPayments = totalPayments.add(payment);
      balance = closing;
      previous = date;
    }
    var net = t.principal().subtract(t.upfrontCost());
    var costs = t.upfrontCost().add(t.installmentCost().multiply(BigDecimal.valueOf(rows.size())));
    return new Schedule(
        POLICY,
        "SIMULACION",
        "ACT/360",
        "PEN 2 HALF_UP; cálculo DECIMAL128; ajuste en última cuota",
        t,
        net,
        regular,
        totalInterest,
        costs,
        totalPayments,
        totalPayments.add(t.upfrontCost()),
        rate(net, t.startDate(), rows),
        List.copyOf(rows));
  }

  // Solve in daily discount q rather than guessing an annual upper bound. All cash flows are
  // positive.
  static Rate rate(BigDecimal net, LocalDate start, List<Installment> rows) {
    if (presentValue(ONE, start, rows).compareTo(net) == 0) return new Rate(BigDecimal.ZERO, ZERO);
    BigDecimal low = BigDecimal.ZERO, high = ONE, q = ONE;
    for (int n = 0; n < 120; n++) {
      q = low.add(high, MC).divide(BigDecimal.TWO, MC);
      if (presentValue(q, start, rows).compareTo(net) > 0) high = q;
      else low = q;
    }
    var annual = ONE.divide(q.pow(360, MC), MC).subtract(ONE, MC);
    require(
        annual.precision() - annual.scale() <= 30,
        "TCEA fuera del dominio numérico; revise el beneficio neto y el plazo");
    return new Rate(annual, presentValue(q, start, rows).subtract(net, MC));
  }

  static BigDecimal presentValue(BigDecimal q, LocalDate start, List<Installment> rows) {
    BigDecimal sum = BigDecimal.ZERO;
    for (var row : rows)
      sum =
          sum.add(
              row.payment()
                  .multiply(q.pow((int) ChronoUnit.DAYS.between(start, row.dueDate()), MC), MC),
              MC);
    return sum;
  }
}
