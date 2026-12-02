package pe.edu.utp.microcreditos.credistock;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import pe.edu.utp.microcreditos.credistock.conditional.ConditionalTrancheMath;

/** Executed by Maven when dependencies are available (NOT run in the standalone stub check). */
class ConditionalTrancheMathTest {
  private static BigDecimal n(String s){ return new BigDecimal(s); }
  @Test void exactTwoTrancheReceipt() {
    assertEquals(0,n("2000.00").compareTo(ConditionalTrancheMath.eventValue(n("5000.00"),n("5.000"),n("0.000"),n("2.000"))));
    assertEquals(0,n("2000.00").compareTo(ConditionalTrancheMath.eventValue(n("5000.00"),n("5.000"),n("2.000"),n("2.000"))));
    assertEquals(0,n("1000.00").compareTo(ConditionalTrancheMath.eventValue(n("5000.00"),n("5.000"),n("4.000"),n("1.000"))));
  }
  @Test void splittingFractionalCentsNeverIncreasesTotal() {
    BigDecimal total=n("100.01"),qty=n("3.000"),one=n("1.000");
    var a=ConditionalTrancheMath.allocate(total,qty,n("0.000"),one);
    var b=ConditionalTrancheMath.allocate(total,qty,one,one);
    var c=ConditionalTrancheMath.allocate(total,qty,n("2.000"),one);
    assertEquals(0,total.compareTo(a.add(b).add(c)));
  }
  @Test void failsOnDoubleAllocation() {
    assertThrows(SecurityFault.class,()->ConditionalTrancheMath.allocate(n("100.00"),n("2.000"),n("2.000"),n("1.000")));
  }
  @Test void failsOnAcceptanceLargerThanOrder() {
    assertThrows(SecurityFault.class,()->ConditionalTrancheMath.eventValue(n("100.00"),n("2.000"),n("2.000"),n("1.000")));
  }
  @Test void rejectsNonEligibleValue() {
    assertThrows(SecurityFault.class,()->ConditionalTrancheMath.allocate(n("0.00"),n("1.000"),n("0.000"),n("1.000")));
  }
  @Test void borrowerContributionIsDistributedBeforePartialReceipts() {
    var amounts=pe.edu.utp.microcreditos.credistock.fulfillment.FulfillmentMath.allocate(
        n("50.00"), java.util.List.of(
          new pe.edu.utp.microcreditos.credistock.fulfillment.FulfillmentMath.Weight(1,n("80.00")),
          new pe.edu.utp.microcreditos.credistock.fulfillment.FulfillmentMath.Weight(2,n("20.00"))));
    assertEquals(0,n("40.00").compareTo(amounts.get(1)));
    assertEquals(0,n("10.00").compareTo(amounts.get(2)));
    assertEquals(0,n("20.00").compareTo(ConditionalTrancheMath.eventValue(amounts.get(1),n("4.000"),n("0.000"),n("2.000"))));
  }

}
