package pe.edu.utp.microcreditos.credistock.risk;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Pure, deterministic service for transactional feature engineering.
 * Operates in-memory over the observed commercial history within a 90-day window.
 */
public final class TransactionalFeatureService {
  private TransactionalFeatureService() {}

  public static final int DEFAULT_WINDOW_DAYS = 90;
  public static final int MIN_VALID_PURCHASES = 3;
  public static final int MIN_DISTINCT_PURCHASE_DAYS = 3;
  public static final int MIN_RELATIONSHIP_DAYS = 14;

  public static final String NATURE_OBSERVED_PURCHASES = "COMPRAS_OBSERVADAS";
  public static final String TYPE_PURCHASE = "COMPRA";
  public static final String TYPE_RETURN = "DEVOLUCION";
  public static final String TYPE_CANCELLATION = "ANULACION";

  private static final MathContext MC = MathContext.DECIMAL128;

  public static TransactionalFeatureProfile calculate(
      List<CommercialHistoryEvent> rawEvents, LocalDate cutoff) {
    return calculate(rawEvents, cutoff, DEFAULT_WINDOW_DAYS, null);
  }

  public static TransactionalFeatureProfile calculate(
      List<CommercialHistoryEvent> rawEvents, LocalDate cutoff, LocalDate firstObservedPurchaseDate) {
    return calculate(rawEvents, cutoff, DEFAULT_WINDOW_DAYS, firstObservedPurchaseDate);
  }

  public static TransactionalFeatureProfile calculateFromMaps(
      List<Map<String, Object>> rawMaps, LocalDate cutoff) {
    return calculateFromMaps(rawMaps, cutoff, null);
  }

  public static TransactionalFeatureProfile calculateFromMaps(
      List<Map<String, Object>> rawMaps, LocalDate cutoff, LocalDate firstObservedPurchaseDate) {
    if (rawMaps == null) {
      return calculate(Collections.emptyList(), cutoff, DEFAULT_WINDOW_DAYS, firstObservedPurchaseDate);
    }
    List<CommercialHistoryEvent> events = new ArrayList<>(rawMaps.size());
    for (Map<String, Object> map : rawMaps) {
      CommercialHistoryEvent ev = CommercialHistoryEvent.fromMap(map);
      if (ev != null) {
        events.add(ev);
      }
    }
    return calculate(events, cutoff, DEFAULT_WINDOW_DAYS, firstObservedPurchaseDate);
  }

  public static TransactionalFeatureProfile calculate(
      List<CommercialHistoryEvent> rawEvents, LocalDate cutoff, int windowDays) {
    return calculate(rawEvents, cutoff, windowDays, null);
  }

  public static TransactionalFeatureProfile calculate(
      List<CommercialHistoryEvent> rawEvents, LocalDate cutoff, int windowDays, LocalDate firstObservedPurchaseDate) {
    Objects.requireNonNull(cutoff, "cutoff date must not be null");
    if (windowDays <= 0) {
      throw new IllegalArgumentException("windowDays must be positive");
    }

    LocalDate windowStart = cutoff.minusDays(windowDays - 1L);

    List<CommercialHistoryEvent> inWindow = (rawEvents == null) ? Collections.emptyList() : rawEvents.stream()
        .filter(e -> e != null && e.eventDate() != null)
        .filter(e -> NATURE_OBSERVED_PURCHASES.equalsIgnoreCase(e.nature()))
        .filter(e -> !e.eventDate().isBefore(windowStart) && !e.eventDate().isAfter(cutoff))
        .toList();

    List<CommercialHistoryEvent> purchases = new ArrayList<>();
    List<CommercialHistoryEvent> returns = new ArrayList<>();
    List<CommercialHistoryEvent> cancellations = new ArrayList<>();

    for (CommercialHistoryEvent e : inWindow) {
      String type = e.eventType() == null ? "" : e.eventType().trim().toUpperCase(Locale.ROOT);
      if (TYPE_PURCHASE.equals(type) && e.amount() != null && e.amount().compareTo(BigDecimal.ZERO) > 0) {
        purchases.add(e);
      } else if (TYPE_RETURN.equals(type) && e.amount() != null && e.amount().compareTo(BigDecimal.ZERO) > 0) {
        returns.add(e);
      } else if (TYPE_CANCELLATION.equals(type)) {
        cancellations.add(e);
      }
    }

    purchases.sort(Comparator.comparing(CommercialHistoryEvent::eventDate)
        .thenComparing(e -> e.id() == null ? "" : e.id()));

    int validPurchases = purchases.size();
    int returnEvents = returns.size();
    int cancellationEvents = cancellations.size();

    List<LocalDate> distinctPurchaseDays = purchases.stream()
        .map(CommercialHistoryEvent::eventDate)
        .distinct()
        .sorted()
        .toList();
    int distinctDaysCount = distinctPurchaseDays.size();

    // Derive earliest observed commercial purchase date on or before cutoff (Alternative A)
    LocalDate earliestFromRaw = (rawEvents == null) ? null : rawEvents.stream()
        .filter(e -> e != null && e.eventDate() != null)
        .filter(e -> NATURE_OBSERVED_PURCHASES.equalsIgnoreCase(e.nature()))
        .filter(e -> TYPE_PURCHASE.equalsIgnoreCase(e.eventType() == null ? "" : e.eventType().trim()))
        .filter(e -> e.amount() != null && e.amount().compareTo(BigDecimal.ZERO) > 0)
        .filter(e -> !e.eventDate().isAfter(cutoff))
        .map(CommercialHistoryEvent::eventDate)
        .min(Comparator.naturalOrder())
        .orElse(null);

    LocalDate effectiveFirstPurchase = firstObservedPurchaseDate;
    if (effectiveFirstPurchase != null && effectiveFirstPurchase.isAfter(cutoff)) {
      effectiveFirstPurchase = null;
    }
    if (effectiveFirstPurchase == null) {
      effectiveFirstPurchase = earliestFromRaw;
    } else if (earliestFromRaw != null && earliestFromRaw.isBefore(effectiveFirstPurchase)) {
      effectiveFirstPurchase = earliestFromRaw;
    }

    Integer observedRelationshipDays = null;
    if (effectiveFirstPurchase != null) {
      observedRelationshipDays = (int) ChronoUnit.DAYS.between(effectiveFirstPurchase, cutoff);
    }

    BigDecimal grossPurchaseAmount = purchases.stream()
        .map(CommercialHistoryEvent::amount)
        .reduce(BigDecimal.ZERO, BigDecimal::add)
        .setScale(2, RoundingMode.HALF_UP);

    BigDecimal averageTicket;
    BigDecimal ticketStdDev;
    BigDecimal ticketCv;

    if (validPurchases > 0) {
      BigDecimal nPurchases = BigDecimal.valueOf(validPurchases);
      averageTicket = grossPurchaseAmount.divide(nPurchases, 2, RoundingMode.HALF_UP);
      BigDecimal meanTicketHighPrec = grossPurchaseAmount.divide(nPurchases, MC);

      BigDecimal varianceTicket = BigDecimal.ZERO;
      for (CommercialHistoryEvent p : purchases) {
        BigDecimal diff = p.amount().subtract(meanTicketHighPrec, MC);
        varianceTicket = varianceTicket.add(diff.pow(2, MC), MC);
      }
      varianceTicket = varianceTicket.divide(nPurchases, MC);
      BigDecimal stdDevHighPrec = varianceTicket.sqrt(MC);
      ticketStdDev = stdDevHighPrec.setScale(2, RoundingMode.HALF_UP);

      if (meanTicketHighPrec.signum() > 0) {
        ticketCv = stdDevHighPrec.divide(meanTicketHighPrec, 4, RoundingMode.HALF_UP);
      } else {
        ticketCv = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
      }
    } else {
      averageTicket = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
      ticketStdDev = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
      ticketCv = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
    }

    BigDecimal purchaseFrequencyPer30d = BigDecimal.valueOf(validPurchases)
        .multiply(BigDecimal.valueOf(30), MC)
        .divide(BigDecimal.valueOf(windowDays), 4, RoundingMode.HALF_UP);

    BigDecimal meanGapDays = null;
    BigDecimal gapStdDevDays = null;
    BigDecimal gapCv = null;

    if (distinctDaysCount >= 2) {
      List<BigDecimal> gaps = new ArrayList<>(distinctDaysCount - 1);
      for (int i = 1; i < distinctDaysCount; i++) {
        long d = ChronoUnit.DAYS.between(distinctPurchaseDays.get(i - 1), distinctPurchaseDays.get(i));
        gaps.add(BigDecimal.valueOf(d));
      }
      BigDecimal kGaps = BigDecimal.valueOf(gaps.size());
      BigDecimal sumGaps = gaps.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
      BigDecimal meanGapHighPrec = sumGaps.divide(kGaps, MC);

      BigDecimal varianceGap = BigDecimal.ZERO;
      for (BigDecimal g : gaps) {
        BigDecimal diff = g.subtract(meanGapHighPrec, MC);
        varianceGap = varianceGap.add(diff.pow(2, MC), MC);
      }
      varianceGap = varianceGap.divide(kGaps, MC);
      BigDecimal stdDevGapHighPrec = varianceGap.sqrt(MC);

      meanGapDays = meanGapHighPrec.setScale(2, RoundingMode.HALF_UP);
      gapStdDevDays = stdDevGapHighPrec.setScale(2, RoundingMode.HALF_UP);
      if (meanGapHighPrec.signum() > 0) {
        gapCv = stdDevGapHighPrec.divide(meanGapHighPrec, 4, RoundingMode.HALF_UP);
      } else {
        gapCv = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
      }
    } else if (distinctDaysCount == 1) {
      meanGapDays = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
      gapStdDevDays = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
      gapCv = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
    }

    BigDecimal totalReturnAmount = returns.stream()
        .map(CommercialHistoryEvent::amount)
        .reduce(BigDecimal.ZERO, BigDecimal::add);

    BigDecimal returnRate;
    if (grossPurchaseAmount.signum() > 0) {
      returnRate = totalReturnAmount.divide(grossPurchaseAmount, 4, RoundingMode.HALF_UP).min(BigDecimal.ONE);
    } else {
      returnRate = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
    }

    int totalPurchasesAndCancellations = validPurchases + cancellationEvents;
    BigDecimal cancellationRate;
    if (totalPurchasesAndCancellations > 0) {
      cancellationRate = BigDecimal.valueOf(cancellationEvents)
          .divide(BigDecimal.valueOf(totalPurchasesAndCancellations), 4, RoundingMode.HALF_UP);
    } else {
      cancellationRate = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
    }

    LocalDate t30Start = cutoff.minusDays(29L);
    BigDecimal amountLast30 = purchases.stream()
        .filter(p -> !p.eventDate().isBefore(t30Start))
        .map(CommercialHistoryEvent::amount)
        .reduce(BigDecimal.ZERO, BigDecimal::add);

    BigDecimal amountPrior60 = purchases.stream()
        .filter(p -> p.eventDate().isBefore(t30Start))
        .map(CommercialHistoryEvent::amount)
        .reduce(BigDecimal.ZERO, BigDecimal::add);

    BigDecimal prior30Normalized = amountPrior60.divide(BigDecimal.valueOf(2), MC);
    BigDecimal recentTrendRatio = null;
    if (prior30Normalized.signum() > 0) {
      recentTrendRatio = amountLast30.divide(prior30Normalized, 4, RoundingMode.HALF_UP);
    }

    List<String> warnings = new ArrayList<>();
    if (validPurchases < MIN_VALID_PURCHASES) {
      warnings.add("COMPRAS_INSUFICIENTES");
    }
    if (distinctDaysCount < MIN_DISTINCT_PURCHASE_DAYS) {
      warnings.add("DIAS_COMPRA_INSUFICIENTES");
    }
    if (observedRelationshipDays == null || observedRelationshipDays < MIN_RELATIONSHIP_DAYS) {
      warnings.add("ANTIGUEDAD_OBSERVADA_INSUFICIENTE");
    }

    boolean sufficientEvidence = warnings.isEmpty();
    if (!sufficientEvidence) {
      warnings.add("OBSERVAR_DATOS_TRANSACCIONALES");
    }

    return new TransactionalFeatureProfile(
        cutoff,
        windowDays,
        validPurchases,
        distinctDaysCount,
        returnEvents,
        cancellationEvents,
        grossPurchaseAmount,
        averageTicket,
        ticketStdDev,
        ticketCv,
        purchaseFrequencyPer30d,
        meanGapDays,
        gapStdDevDays,
        gapCv,
        returnRate,
        cancellationRate,
        observedRelationshipDays,
        recentTrendRatio,
        sufficientEvidence,
        List.copyOf(warnings),
        effectiveFirstPurchase
    );
  }
}
