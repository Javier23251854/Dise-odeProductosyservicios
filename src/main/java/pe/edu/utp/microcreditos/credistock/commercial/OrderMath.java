package pe.edu.utp.microcreditos.credistock.commercial;

import java.math.*;
import pe.edu.utp.microcreditos.credistock.SecurityFault;

/** Precios por presentación. Redondeo por línea; no crea deuda ni calcula interés. */
public final class OrderMath {
  private OrderMath() {}

  public record Line(
      BigDecimal baseQuantity,
      BigDecimal grossNet,
      BigDecimal discount,
      BigDecimal net,
      BigDecimal tax,
      BigDecimal total,
      BigDecimal eligible) {}

  public record Funding(
      BigDecimal confirmedContribution,
      BigDecimal nonEligible,
      BigDecimal uncoveredNonEligible,
      BigDecimal financeable) {}

  public static BigDecimal money(BigDecimal n) {
    return n.setScale(2, RoundingMode.HALF_UP);
  }

  public static Line line(
      BigDecimal quantity,
      BigDecimal factor,
      BigDecimal price,
      BigDecimal taxRate,
      BigDecimal discountRate,
      boolean eligible) {
    if (quantity.signum() <= 0
        || quantity.scale() > 3
        || factor.signum() <= 0
        || factor.scale() > 3
        || price.signum() < 0
        || taxRate.signum() < 0
        || taxRate.compareTo(BigDecimal.ONE) > 0
        || discountRate.signum() < 0
        || discountRate.compareTo(BigDecimal.ONE) > 0)
      throw new SecurityFault(400, "Datos de línea fuera de rango");
    BigDecimal raw = money(quantity.multiply(price)),
        discount = money(raw.multiply(discountRate)),
        net = raw.subtract(discount),
        tax = money(net.multiply(taxRate)),
        total = net.add(tax),
        base;
    try {
      base = quantity.multiply(factor).setScale(3, RoundingMode.UNNECESSARY);
    } catch (ArithmeticException e) {
      throw new SecurityFault(400, "Cantidad base requiere como máximo tres decimales");
    }
    return new Line(
        base, raw, discount, net, tax, total, eligible ? total : money(BigDecimal.ZERO));
  }

  public static Funding funding(BigDecimal total, BigDecimal eligible, BigDecimal confirmed) {
    if (confirmed.signum() < 0
        || confirmed.compareTo(total) > 0
        || eligible.signum() < 0
        || eligible.compareTo(total) > 0)
      throw new SecurityFault(409, "Aporte o importe elegible incompatible");
    BigDecimal n = total.subtract(eligible);
    return new Funding(
        money(confirmed),
        money(n),
        money(n.subtract(confirmed).max(BigDecimal.ZERO)),
        money(total.subtract(confirmed).min(eligible).max(BigDecimal.ZERO)));
  }
}
