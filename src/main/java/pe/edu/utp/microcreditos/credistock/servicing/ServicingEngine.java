package pe.edu.utp.microcreditos.credistock.servicing;

import java.math.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import pe.edu.utp.microcreditos.credistock.SecurityFault;
import pe.edu.utp.microcreditos.credistock.finance.FinancialEngine;
import pe.edu.utp.microcreditos.credistock.fulfillment.FulfillmentMath;

/** B09A/B09B2 projection with exact payment imputation. */
public final class ServicingEngine {
  private ServicingEngine() {}

  public static final String POLICY = "CS-SERVICE-SIM-2";
  public static final java.util.List<String> SUPPORTED_POLICIES = java.util.List.of("CS-SERVICE-SIM-1", "CS-SERVICE-SIM-2");
  static final MathContext MC = MathContext.DECIMAL128;
  static final BigDecimal Z = new BigDecimal("0.00");

  
  public record Payment(String id, BigDecimal amount, LocalDate valueDate, String choice, long sequence) {}
  
  public record AllocationLine(String component, Integer installmentNo, BigDecimal amount) {}
  
  public record AllocationResult(
      String paymentId,
      BigDecimal moraApplied,
      BigDecimal interestApplied,
      BigDecimal capitalApplied,
      BigDecimal remainder,
      List<AllocationLine> lines) {}

  public record Adjustment(
      String id, BigDecimal delta, LocalDate valueDate, String reversalOf, long sequence) {}

  public record PrincipalRow(
      int installment,
      LocalDate dueDate,
      BigDecimal originalPrincipal,
      BigDecimal adjustedPrincipal,
      boolean overdue) {}

  public record Segment(
      LocalDate from,
      LocalDate to,
      long days,
      BigDecimal outstandingPrincipal,
      BigDecimal overduePrincipal,
      BigDecimal interestUnrounded,
      BigDecimal lateInterestUnrounded) {}

  public record Position(
      LocalDate asOf,
      BigDecimal originalPrincipal,
      BigDecimal adjustmentTotal,
      BigDecimal principal,
      BigDecimal earnedInterest,
      BigDecimal lateInterest,
      BigDecimal total,
      BigDecimal overduePrincipal,
      long daysPastDue,
      String state,
      List<PrincipalRow> principalSchedule,
      List<Segment> segments,
      List<String> appliedAdjustments,
      List<AllocationResult> appliedPayments) {}

  static void require(boolean b, String m) {
    if (!b) throw new SecurityFault(422, m);
  }

  static BigDecimal money(BigDecimal n) {
    return FinancialEngine.money(n);
  }

  static BigDecimal total(BigDecimal[] values) {
    return Arrays.stream(values).reduce(Z, BigDecimal::add);
  }

  static BigDecimal overdue(
      FinancialEngine.Schedule schedule, BigDecimal[] values, LocalDate date) {
    BigDecimal result = Z;
    for (int n = 0; n < values.length; n++)
      if (!schedule.installments().get(n).dueDate().isAfter(date)) result = result.add(values[n]);
    return result;
  }

  public static Position calculate(
      FinancialEngine.Schedule schedule,
      List<Adjustment> input,
      BigDecimal nominalLateRate,
      LocalDate asOf) {
    return calculateWithPayments(schedule, input, List.of(), nominalLateRate, asOf);
  }

  public static Position calculateWithPayments(
      FinancialEngine.Schedule schedule,
      List<Adjustment> input,
      List<Payment> payments,
      BigDecimal nominalLateRate,
      LocalDate asOf) {
    var terms = FinancialEngine.normalize(schedule.terms());
    require(
        terms.installmentCost().signum() == 0 && terms.upfrontCost().signum() == 0,
        "B09A requiere cronograma sin cargos; catálogo de cargos pendiente");
    require(
        nominalLateRate != null
            && nominalLateRate.signum() >= 0
            && nominalLateRate.compareTo(BigDecimal.ONE) <= 0
            && nominalLateRate.scale() <= 12,
        "Tasa nominal decimal sintética entre 0 y 1; no representa un tope legal");
    require(
        asOf != null
            && !asOf.isBefore(terms.startDate())
            && ChronoUnit.DAYS.between(terms.startDate(), asOf) <= 3653,
        "Corte fuera del horizonte de simulación");
    var all = new ArrayList<>(input);
    var pays = new ArrayList<>(payments);
    pays.sort(Comparator.comparing(Payment::valueDate).thenComparingLong(Payment::sequence));
    all.sort(Comparator.comparing(Adjustment::valueDate).thenComparingLong(Adjustment::sequence));
    require(
        all.stream().map(Adjustment::id).distinct().count() == all.size(), "Ajustes duplicados");
    require(
        all.stream()
            .allMatch(
                a ->
                    a.id() != null
                        && a.delta() != null
                        && a.delta().signum() != 0
                        && a.delta().scale() <= 2
                        && !a.valueDate().isBefore(terms.startDate())),
        "Ajuste inválido");
    var rows = schedule.installments();
    BigDecimal[] balances =
        rows.stream().map(FinancialEngine.Installment::principal).toArray(BigDecimal[]::new);
    require(
        total(balances).compareTo(terms.principal()) == 0, "Capital del cronograma no coincide");
    var dates = new TreeSet<LocalDate>();
    dates.add(terms.startDate());
    dates.add(asOf);
    for (var r : rows) if (!r.dueDate().isAfter(asOf)) dates.add(r.dueDate());
    for (var a : all) if (!a.valueDate().isAfter(asOf)) dates.add(a.valueDate());
    for (var p : pays) if (!p.valueDate().isAfter(asOf)) dates.add(p.valueDate());
    var reductions = new HashMap<String, BigDecimal[]>();
    var usedReversals = new HashMap<String, BigDecimal[]>();
    var applied = new ArrayList<String>();
    var appliedPayments = new ArrayList<AllocationResult>();
    var segments = new ArrayList<Segment>();
    BigDecimal closedInterest = Z, periodInterest = BigDecimal.ZERO, mora = BigDecimal.ZERO;
    LocalDate previous = terms.startDate(), interestSegmentStart = previous;
    BigDecimal factor = FinancialEngine.dailyFactor(terms.tea());
    for (var date : dates) {
      long days = ChronoUnit.DAYS.between(previous, date);
      if (days > 0) {
        BigDecimal principal = total(balances), lateBase = overdue(schedule, balances, previous);
        int before = (int) ChronoUnit.DAYS.between(interestSegmentStart, previous),
            after = (int) ChronoUnit.DAYS.between(interestSegmentStart, date);
        BigDecimal interest =
            principal.multiply(factor.pow(after, MC).subtract(factor.pow(before, MC), MC), MC);
        BigDecimal late =
            lateBase
                .multiply(nominalLateRate, MC)
                .multiply(BigDecimal.valueOf(days), MC)
                .divide(BigDecimal.valueOf(360), MC);
        periodInterest = periodInterest.add(interest, MC);
        mora = mora.add(late, MC);
        segments.add(new Segment(previous, date, days, principal, lateBase, interest, late));
      }
      if (rows.stream().anyMatch(r -> r.dueDate().equals(date))) {
        closedInterest = closedInterest.add(money(periodInterest));
        periodInterest = BigDecimal.ZERO;
        interestSegmentStart = date;
      }
      for (var a : all)
        if (a.valueDate().equals(date)) {
          if (a.delta().signum() < 0) {
            require(a.reversalOf() == null, "Una reducción no puede ser un reverso");
            BigDecimal pending = a.delta().negate();
            require(pending.compareTo(total(balances)) <= 0, "Ajuste superior a capital pendiente");
            var allocation = new BigDecimal[balances.length];
            Arrays.fill(allocation, Z);
            // First cure oldest due principal; then preserve future dates with proportional
            // reductions.
            for (int n = 0; n < balances.length; n++)
              if (!rows.get(n).dueDate().isAfter(date)) {
                BigDecimal take = balances[n].min(pending);
                allocation[n] = take;
                balances[n] = balances[n].subtract(take);
                pending = pending.subtract(take);
              }
            if (pending.signum() > 0) {
              var weights = new ArrayList<FulfillmentMath.Weight>();
              for (int n = 0; n < balances.length; n++)
                weights.add(new FulfillmentMath.Weight(n, balances[n]));
              var shares = FulfillmentMath.allocate(pending, weights);
              for (int n = 0; n < balances.length; n++) {
                allocation[n] = allocation[n].add(shares.get(n));
                balances[n] = balances[n].subtract(shares.get(n));
              }
            }
            reductions.put(a.id(), allocation);
            BigDecimal[] restored = new BigDecimal[balances.length];
            Arrays.fill(restored, Z);
            usedReversals.put(a.id(), restored);
          } else {
            require(
                a.reversalOf() != null && reductions.containsKey(a.reversalOf()),
                "Reverso sin reducción anterior en fecha valor");
            var original = reductions.get(a.reversalOf());
            var restored = usedReversals.get(a.reversalOf());
            var weights = new ArrayList<FulfillmentMath.Weight>();
            for (int n = 0; n < balances.length; n++)
              weights.add(new FulfillmentMath.Weight(n, original[n].subtract(restored[n])));
            require(
                a.delta()
                        .compareTo(
                            weights.stream()
                                .map(FulfillmentMath.Weight::eligible)
                                .reduce(Z, BigDecimal::add))
                    <= 0,
                "Reverso superior al ajuste original pendiente");
            var shares = FulfillmentMath.allocate(a.delta(), weights);
            for (int n = 0; n < balances.length; n++) {
              balances[n] = balances[n].add(shares.get(n));
              restored[n] = restored[n].add(shares.get(n));
            }
          }
          require(
              total(balances).compareTo(terms.principal()) <= 0,
              "Capital superior al desembolso original");
          applied.add(a.id());
          interestSegmentStart = date;
        }

      for (var pay : pays) {
        if (pay.valueDate().equals(date)) {
          BigDecimal remaining = pay.amount();
          BigDecimal moraApp = Z, intApp = Z, capApp = Z;
          var lines = new ArrayList<AllocationLine>();

          BigDecimal currentMora = money(mora);
          if (currentMora.signum() > 0 && remaining.signum() > 0) {
            BigDecimal take = currentMora.min(remaining);
            moraApp = take;
            mora = currentMora.subtract(take);
            remaining = remaining.subtract(take);
            lines.add(new AllocationLine("MORA", null, take));
          }

          BigDecimal currentInt = closedInterest.add(money(periodInterest));
          if (currentInt.signum() > 0 && remaining.signum() > 0) {
            BigDecimal take = currentInt.min(remaining);
            intApp = take;
            if (take.compareTo(closedInterest) <= 0) {
              closedInterest = closedInterest.subtract(take);
            } else {
              periodInterest = periodInterest.subtract(take.subtract(closedInterest));
              closedInterest = Z;
            }
            remaining = remaining.subtract(take);
            lines.add(new AllocationLine("INTERES", null, take));
          }

          if (remaining.signum() > 0) {
            for (int n = 0; n < balances.length && remaining.signum() > 0; n++) {
              if (!rows.get(n).dueDate().isAfter(date) && balances[n].signum() > 0) {
                BigDecimal take = balances[n].min(remaining);
                balances[n] = balances[n].subtract(take);
                capApp = capApp.add(take);
                remaining = remaining.subtract(take);
                lines.add(new AllocationLine("CAPITAL", rows.get(n).number(), take));
              }
            }
          }

          if (remaining.signum() > 0 && !pay.choice().equals("NORMAL")) {
            if (pay.choice().equals("PREPAGO_PLAZO")) {
              for (int n = balances.length - 1; n >= 0 && remaining.signum() > 0; n--) {
                if (balances[n].signum() > 0) {
                  BigDecimal take = balances[n].min(remaining);
                  balances[n] = balances[n].subtract(take);
                  capApp = capApp.add(take);
                  remaining = remaining.subtract(take);
                  lines.add(new AllocationLine("CAPITAL", rows.get(n).number(), take));
                }
              }
            } else if (pay.choice().equals("PREPAGO_CUOTA")) {
              BigDecimal totalFuture = Z;
              var weights = new ArrayList<FulfillmentMath.Weight>();
              for (int n = 0; n < balances.length; n++) {
                if (balances[n].signum() > 0) {
                  weights.add(new FulfillmentMath.Weight(n, balances[n]));
                  totalFuture = totalFuture.add(balances[n]);
                }
              }
              BigDecimal toApply = remaining.min(totalFuture);
              if (toApply.signum() > 0) {
                var shares = FulfillmentMath.allocate(toApply, weights);
                for (int n = 0; n < balances.length; n++) {
                  if (shares.containsKey(n) && shares.get(n) != null && shares.get(n).signum() > 0) {
                    BigDecimal take = shares.get(n);
                    balances[n] = balances[n].subtract(take);
                    capApp = capApp.add(take);
                    remaining = remaining.subtract(take);
                    lines.add(new AllocationLine("CAPITAL", rows.get(n).number(), take));
                  }
                }
              }
            } else { // ADELANTO
              for (int n = 0; n < balances.length && remaining.signum() > 0; n++) {
                if (balances[n].signum() > 0) {
                  BigDecimal take = balances[n].min(remaining);
                  balances[n] = balances[n].subtract(take);
                  capApp = capApp.add(take);
                  remaining = remaining.subtract(take);
                  lines.add(new AllocationLine("CAPITAL", rows.get(n).number(), take));
                }
              }
            }
          }

          appliedPayments.add(new AllocationResult(pay.id(), moraApp, intApp, capApp, remaining, lines));
        }
      }
      // R03B: Precisar interés compensatorio por tramo cuando cambia capital
      if (pays.stream().anyMatch(p -> p.valueDate().equals(date))) {
        interestSegmentStart = date;
      }
      previous = date;
    }
    BigDecimal principal = total(balances),
        interest = closedInterest.add(money(periodInterest)),
        late = money(mora),
        past = Z;
    long dpd = 0;
    var resultRows = new ArrayList<PrincipalRow>();
    for (int n = 0; n < balances.length; n++) {
      var row = rows.get(n);
      boolean isLate = row.dueDate().isBefore(asOf) && balances[n].signum() > 0;
      if (isLate) {
        past = past.add(balances[n]);
        dpd = Math.max(dpd, ChronoUnit.DAYS.between(row.dueDate(), asOf));
      }
      resultRows.add(
          new PrincipalRow(row.number(), row.dueDate(), row.principal(), balances[n], isLate));
    }
    BigDecimal total = principal.add(interest).add(late);
    return new Position(
        asOf,
        terms.principal(),
        principal.subtract(terms.principal()),
        principal,
        interest,
        late,
        total,
        past,
        dpd,
        total.signum() == 0
            ? "SIN_SALDO_SIMULADO"
            : past.signum() > 0 ? "CAPITAL_VENCIDO" : "SIN_CAPITAL_VENCIDO",
        List.copyOf(resultRows),
        List.copyOf(segments),
        List.copyOf(applied),
        List.copyOf(appliedPayments));
  }

  public static boolean canClose(Position position) {
    return position.principal().signum() == 0 
        && position.earnedInterest().signum() == 0 
        && position.lateInterest().signum() == 0
        && position.overduePrincipal().signum() == 0;
  }

  public static boolean isRegularized(Position position) {
    return position.overduePrincipal().signum() == 0 
        && position.lateInterest().signum() == 0
        && position.principal().signum() > 0;
  }
}
