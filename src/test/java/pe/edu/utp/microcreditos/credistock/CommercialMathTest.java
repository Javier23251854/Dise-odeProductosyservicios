package pe.edu.utp.microcreditos.credistock;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import pe.edu.utp.microcreditos.credistock.commercial.OrderMath;

class CommercialMathTest {
  static BigDecimal d(String s) {
    return new BigDecimal(s);
  }

  @Test
  void precioPorCajaNoSeMultiplicaDosVecesPorDoce() {
    var l = OrderMath.line(d("2"), d("12"), d("50"), d(".18"), d(".10"), true);
    assertEquals(d("24.000"), l.baseQuantity());
    assertEquals(d("90.00"), l.net());
    assertEquals(d("16.20"), l.tax());
    assertEquals(d("106.20"), l.total());
  }

  @Test
  void aporteConfirmadoCubreNoElegiblePrimero() {
    var pending = OrderMath.funding(d("151.60"), d("106.20"), d("0"));
    assertEquals(d("45.40"), pending.uncoveredNonEligible());
    assertEquals(d("106.20"), pending.financeable());
    var paid = OrderMath.funding(d("151.60"), d("106.20"), d("65.40"));
    assertEquals(d("0.00"), paid.uncoveredNonEligible());
    assertEquals(d("86.20"), paid.financeable());
  }

  @Test
  void redondeoHalfUpPorLinea() {
    var l = OrderMath.line(d("1"), d("1"), d(".05"), d(".10"), d("0"), true);
    assertEquals(d(".01"), l.tax());
    assertEquals(d(".06"), l.total());
  }

  @Test
  void noCreaSaldoNegativo() {
    assertEquals(d("0.00"), OrderMath.funding(d("100"), d("50"), d("100")).financeable());
    assertThrows(SecurityFault.class, () -> OrderMath.funding(d("100"), d("50"), d("101")));
  }

  @Test
  void noTruncaCantidadBase() {
    assertThrows(
        SecurityFault.class,
        () -> OrderMath.line(d(".123"), d(".123"), d("10"), d("0"), d("0"), true));
  }
}
