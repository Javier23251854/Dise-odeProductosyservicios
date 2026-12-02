package pe.edu.utp.microcreditos.credistock.risk;

import java.math.BigDecimal;
import java.util.List;

/**
 * Observed internal credit servicing behavior profile for a commerce.
 */
public record CreditBehaviorProfile(
    int previousCredits,
    int maturedInstallments,
    int installmentsPaidOnTime,
    BigDecimal onTimePaymentRate,
    Integer maxObservedDpd,
    boolean sufficientEvidence,
    List<String> reasons
) {}
