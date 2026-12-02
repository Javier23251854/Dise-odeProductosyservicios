package pe.edu.utp.microcreditos.credistock.risk;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Deterministic and pure profile of transactional features computed over the observed history window.
 */
public record TransactionalFeatureProfile(
    LocalDate cutoff,
    int windowDays,

    int validPurchases,
    int distinctPurchaseDays,
    int returnEvents,
    int cancellationEvents,

    BigDecimal grossPurchaseAmount,
    BigDecimal averageTicket,
    BigDecimal ticketStdDev,
    BigDecimal ticketCv,

    BigDecimal purchaseFrequencyPer30d,

    BigDecimal meanGapDays,
    BigDecimal gapStdDevDays,
    BigDecimal gapCv,

    BigDecimal returnRate,
    BigDecimal cancellationRate,

    Integer observedRelationshipDays,
    BigDecimal recentTrendRatio,

    boolean sufficientEvidence,
    List<String> warnings,
    LocalDate firstObservedPurchaseDate
) {
  public TransactionalFeatureProfile(
      LocalDate cutoff,
      int windowDays,
      int validPurchases,
      int distinctPurchaseDays,
      int returnEvents,
      int cancellationEvents,
      BigDecimal grossPurchaseAmount,
      BigDecimal averageTicket,
      BigDecimal ticketStdDev,
      BigDecimal ticketCv,
      BigDecimal purchaseFrequencyPer30d,
      BigDecimal meanGapDays,
      BigDecimal gapStdDevDays,
      BigDecimal gapCv,
      BigDecimal returnRate,
      BigDecimal cancellationRate,
      Integer observedRelationshipDays,
      BigDecimal recentTrendRatio,
      boolean sufficientEvidence,
      List<String> warnings) {
    this(
        cutoff,
        windowDays,
        validPurchases,
        distinctPurchaseDays,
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
        warnings,
        null);
  }
}
