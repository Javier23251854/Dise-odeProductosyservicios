package pe.edu.utp.microcreditos.credistock.fulfillment;

import java.math.*;
import java.util.*;

/** All funding allocations are exact in cents; no floating-point money. */
public final class FulfillmentMath {
  private FulfillmentMath() {}

  public record Weight(int line, BigDecimal eligible) {}

  public static Map<Integer, BigDecimal> allocate(BigDecimal principal, List<Weight> weights) {
    if (principal.signum() <= 0 || weights.isEmpty())
      throw new IllegalArgumentException("Capital o líneas inválidos");
    BigDecimal total =
        weights.stream().map(Weight::eligible).reduce(BigDecimal.ZERO, BigDecimal::add);
    if (total.compareTo(principal) < 0
        || weights.stream().anyMatch(w -> w.eligible().signum() < 0)
        || weights.stream().map(Weight::line).distinct().count() != weights.size())
      throw new IllegalArgumentException("Pesos inválidos");
    BigInteger cents = principal.movePointRight(2).toBigIntegerExact();
    var amounts = new LinkedHashMap<Integer, BigDecimal>();
    var fractions = new HashMap<Integer, BigDecimal>();
    long used = 0;
    for (var w : weights) {
      var raw = new BigDecimal(cents).multiply(w.eligible());
      var whole = raw.divideToIntegralValue(total).toBigIntegerExact();
      used += whole.longValueExact();
      amounts.put(w.line(), new BigDecimal(whole, 2));
      fractions.put(w.line(), raw.remainder(total));
    }
    var order = new ArrayList<>(weights);
    order.sort(
        Comparator.<Weight, BigDecimal>comparing(w -> fractions.get(w.line()))
            .reversed()
            .thenComparingInt(Weight::line));
    long remaining = cents.longValueExact() - used;
    for (int n = 0; n < remaining; n++) {
      int line = order.get(n).line();
      amounts.put(line, amounts.get(line).add(new BigDecimal("0.01")));
    }
    return amounts;
  }

  public static BigDecimal recognized(
      BigDecimal allocated, BigDecimal accepted, BigDecimal ordered) {
    if (ordered.signum() <= 0 || accepted.signum() < 0 || accepted.compareTo(ordered) > 0)
      throw new IllegalArgumentException("Cantidad fuera del pedido");
    return allocated.multiply(accepted).divide(ordered, 2, RoundingMode.HALF_UP);
  }
}
