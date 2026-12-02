package pe.edu.utp.microcreditos.credistock;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import pe.edu.utp.microcreditos.credistock.fulfillment.FulfillmentMath;

class FulfillmentMathTest {
  BigDecimal n(String x) {
    return new BigDecimal(x);
  }

  @Test
  void proportionPreservesFinancedCents() {
    var r =
        FulfillmentMath.allocate(
            n("1000.00"),
            List.of(
                new FulfillmentMath.Weight(1, n("700")), new FulfillmentMath.Weight(2, n("300"))));
    assertEquals(n("700.00"), r.get(1));
    assertEquals(n("300.00"), r.get(2));
  }

  @Test
  void remainderTiesUseLineOrder() {
    var r =
        FulfillmentMath.allocate(
            n("0.05"),
            List.of(
                new FulfillmentMath.Weight(3, n("1")),
                new FulfillmentMath.Weight(2, n("1")),
                new FulfillmentMath.Weight(1, n("1"))));
    assertEquals(n("0.02"), r.get(1));
    assertEquals(n("0.02"), r.get(2));
    assertEquals(n("0.01"), r.get(3));
  }

  @Test
  void recognizesCumulativeQuantityAndExcludesNonEligibleLine() {
    var r =
        FulfillmentMath.allocate(
            n("700.00"),
            List.of(
                new FulfillmentMath.Weight(1, n("1000")), new FulfillmentMath.Weight(2, n("0"))));
    assertEquals(n("490.00"), FulfillmentMath.recognized(r.get(1), n("7"), n("10")));
    assertEquals(n("0.00"), r.get(2));
  }

  @Test
  void rejectsOverReceiptAndInvalidFunding() {
    assertThrows(
        IllegalArgumentException.class,
        () -> FulfillmentMath.recognized(n("1000"), n("11"), n("10")));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            FulfillmentMath.allocate(n("1000"), List.of(new FulfillmentMath.Weight(1, n("999")))));
  }
}
