package pe.edu.utp.microcreditos.credistock.conditional;

import java.math.*;
import pe.edu.utp.microcreditos.credistock.SecurityFault;

/** Versioned, order-line-based accrual. No floating-point amounts and no shipping financed. */
public final class ConditionalTrancheMath {
  public static final String POLICY = "CS-TRANCHE-ALLOCATION-1";
  private ConditionalTrancheMath() {}

  public static BigDecimal eventValue(BigDecimal lineEligible, BigDecimal ordered,
      BigDecimal acceptedBefore, BigDecimal acceptedEvent) {
    check(lineEligible, ordered, acceptedBefore, acceptedEvent);
    if (acceptedBefore.add(acceptedEvent).compareTo(ordered) > 0)
      throw new SecurityFault(409, "Recepcion acumulada supera la cantidad ordenada");
    return share(lineEligible, ordered, acceptedBefore.add(acceptedEvent))
        .subtract(share(lineEligible, ordered, acceptedBefore));
  }

  /** Delta of cumulative rounded entitlement prevents extra cents across partial allocations. */
  public static BigDecimal allocate(BigDecimal value, BigDecimal eventQuantity,
      BigDecimal alreadyQuantity, BigDecimal requestedQuantity) {
    check(value, eventQuantity, alreadyQuantity, requestedQuantity);
    if (alreadyQuantity.add(requestedQuantity).compareTo(eventQuantity) > 0)
      throw new SecurityFault(409, "La recepcion ya fue asignada");
    BigDecimal result = share(value, eventQuantity, alreadyQuantity.add(requestedQuantity))
        .subtract(share(value, eventQuantity, alreadyQuantity));
    if (result.signum() <= 0) throw new SecurityFault(409, "Asignacion sin importe financiable");
    return result;
  }

  private static BigDecimal share(BigDecimal amount, BigDecimal denominator, BigDecimal quantity) {
    return amount.multiply(quantity).divide(denominator, 2, RoundingMode.HALF_UP);
  }

  private static void check(BigDecimal total, BigDecimal ordered, BigDecimal base, BigDecimal qty) {
    if (total == null || ordered == null || base == null || qty == null
        || total.signum() < 0 || total.scale() > 2 || ordered.signum() <= 0
        || base.signum() < 0 || qty.signum() <= 0 || base.scale() > 3 || qty.scale() > 3)
      throw new SecurityFault(422, "Magnitud de asignacion invalida");
  }
}
