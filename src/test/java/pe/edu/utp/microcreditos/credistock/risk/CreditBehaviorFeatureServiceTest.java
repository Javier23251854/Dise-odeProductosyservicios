package pe.edu.utp.microcreditos.credistock.risk;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

public class CreditBehaviorFeatureServiceTest {

  private static final LocalDate BASE_DATE = LocalDate.of(2026, 10, 1);

  @Test
  void zeroPreviousCreditsProducesNullScoreWithoutPenalty() {
    var profile = CreditBehaviorFeatureService.calculate(0, List.of());
    assertEquals(0, profile.previousCredits());
    assertEquals(0, profile.maturedInstallments());
    assertFalse(profile.sufficientEvidence());
    assertNull(CreditBehaviorFeatureService.calculateScore(profile));
  }

  @Test
  void lessThanThreeMaturedInstallmentsIsInsufficientEvidence() {
    var list = List.of(
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 1, BASE_DATE.minusMonths(2), BASE_DATE.minusMonths(2), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 2, BASE_DATE.minusMonths(1), BASE_DATE.minusMonths(1), 0));
    var profile = CreditBehaviorFeatureService.calculate(1, list);
    assertEquals(2, profile.maturedInstallments());
    assertFalse(profile.sufficientEvidence());
    assertTrue(profile.reasons().contains("CUOTAS_MADURAS_INSUFICIENTES"));
    assertNull(CreditBehaviorFeatureService.calculateScore(profile));
  }

  @Test
  void threeMaturedInstallmentsAllOnTimeYieldsPerfectScore() {
    var list = List.of(
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 1, BASE_DATE.minusMonths(3), BASE_DATE.minusMonths(3), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 2, BASE_DATE.minusMonths(2), BASE_DATE.minusMonths(2), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 3, BASE_DATE.minusMonths(1), BASE_DATE.minusMonths(1), -2));
    var profile = CreditBehaviorFeatureService.calculate(1, list);
    assertTrue(profile.sufficientEvidence());
    assertEquals(3, profile.installmentsPaidOnTime());
    assertEquals(new BigDecimal("1.0000"), profile.onTimePaymentRate());
    assertEquals(0, profile.maxObservedDpd());

    BigDecimal score = CreditBehaviorFeatureService.calculateScore(profile);
    assertEquals(new BigDecimal("100.00"), score);
  }

  @Test
  void dpdFactorScalesProperly() {
    // 4 installments: 3 on time (75%), max DPD = 5 (factor 0.90) -> score = 75 * 0.90 = 67.50
    var list1to7 = List.of(
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 1, BASE_DATE.minusMonths(4), BASE_DATE.minusMonths(4), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 2, BASE_DATE.minusMonths(3), BASE_DATE.minusMonths(3), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 3, BASE_DATE.minusMonths(2), BASE_DATE.minusMonths(2), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 4, BASE_DATE.minusMonths(1), BASE_DATE.minusMonths(1).plusDays(5), 5));
    var prof1 = CreditBehaviorFeatureService.calculate(1, list1to7);
    assertEquals(new BigDecimal("67.50"), CreditBehaviorFeatureService.calculateScore(prof1));

    // DPD 15 (factor 0.70) -> 75 * 0.70 = 52.50
    var list8to30 = List.of(
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 1, BASE_DATE.minusMonths(4), BASE_DATE.minusMonths(4), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 2, BASE_DATE.minusMonths(3), BASE_DATE.minusMonths(3), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 3, BASE_DATE.minusMonths(2), BASE_DATE.minusMonths(2), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 4, BASE_DATE.minusMonths(1), BASE_DATE.minusMonths(1).plusDays(15), 15));
    var prof2 = CreditBehaviorFeatureService.calculate(1, list8to30);
    assertEquals(new BigDecimal("52.50"), CreditBehaviorFeatureService.calculateScore(prof2));

    // DPD 45 (factor 0.40) -> 75 * 0.40 = 30.00
    var list31to60 = List.of(
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 1, BASE_DATE.minusMonths(4), BASE_DATE.minusMonths(4), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 2, BASE_DATE.minusMonths(3), BASE_DATE.minusMonths(3), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 3, BASE_DATE.minusMonths(2), BASE_DATE.minusMonths(2), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 4, BASE_DATE.minusMonths(1), BASE_DATE.minusMonths(1).plusDays(45), 45));
    var prof3 = CreditBehaviorFeatureService.calculate(1, list31to60);
    assertEquals(new BigDecimal("30.00"), CreditBehaviorFeatureService.calculateScore(prof3));

    // DPD > 60 (factor 0.20) -> 75 * 0.20 = 15.00
    var listOver60 = List.of(
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 1, BASE_DATE.minusMonths(4), BASE_DATE.minusMonths(4), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 2, BASE_DATE.minusMonths(3), BASE_DATE.minusMonths(3), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 3, BASE_DATE.minusMonths(2), BASE_DATE.minusMonths(2), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 4, BASE_DATE.minusMonths(1), BASE_DATE.minusMonths(1).plusDays(70), 70));
    var prof4 = CreditBehaviorFeatureService.calculate(1, listOver60);
    assertEquals(new BigDecimal("15.00"), CreditBehaviorFeatureService.calculateScore(prof4));
  }

  @Test
  void unpaidInstallmentDueTodayHasZeroDpdButIsNotCountedAsOnTime() {
    var list = List.of(
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 1, BASE_DATE.minusMonths(2), BASE_DATE.minusMonths(2), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 2, BASE_DATE.minusMonths(1), BASE_DATE.minusMonths(1), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 3, BASE_DATE, null, 0)); // unpaid, due today, DPD 0
    var profile = CreditBehaviorFeatureService.calculate(1, list);
    assertEquals(3, profile.maturedInstallments());
    assertEquals(2, profile.installmentsPaidOnTime(),
        "Una cuota impaga que vence hoy no debe contarse como pagada a tiempo");
    assertEquals(new BigDecimal("0.6667"), profile.onTimePaymentRate());
    assertEquals(0, profile.maxObservedDpd());
  }

  @Test
  void installmentPaidOnDueDateIsCountedAsOnTimeWithZeroDpd() {
    var list = List.of(
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 1, BASE_DATE.minusMonths(2), BASE_DATE.minusMonths(2), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 2, BASE_DATE.minusMonths(1), BASE_DATE.minusMonths(1), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 3, BASE_DATE, BASE_DATE, 0));
    var profile = CreditBehaviorFeatureService.calculate(1, list);
    assertEquals(3, profile.maturedInstallments());
    assertEquals(3, profile.installmentsPaidOnTime());
    assertEquals(new BigDecimal("1.0000"), profile.onTimePaymentRate());
    assertEquals(0, profile.maxObservedDpd());
    assertEquals(new BigDecimal("100.00"), CreditBehaviorFeatureService.calculateScore(profile));
  }

  @Test
  void installmentPrepaidIsCountedAsOnTimeWithZeroDpd() {
    var list = List.of(
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 1, BASE_DATE.minusMonths(2), BASE_DATE.minusMonths(2), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 2, BASE_DATE.minusMonths(1), BASE_DATE.minusMonths(1), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 3, BASE_DATE, BASE_DATE.minusDays(5), 0));
    var profile = CreditBehaviorFeatureService.calculate(1, list);
    assertEquals(3, profile.maturedInstallments());
    assertEquals(3, profile.installmentsPaidOnTime());
    assertEquals(new BigDecimal("1.0000"), profile.onTimePaymentRate());
    assertEquals(0, profile.maxObservedDpd());
  }

  @Test
  void installmentPaidOneDayLateIsNotCountedAsOnTimeAndHasDpdOne() {
    var list = List.of(
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 1, BASE_DATE.minusMonths(2), BASE_DATE.minusMonths(2), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 2, BASE_DATE.minusMonths(1), BASE_DATE.minusMonths(1), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 3, BASE_DATE, BASE_DATE.plusDays(1), 1));
    var profile = CreditBehaviorFeatureService.calculate(1, list);
    assertEquals(3, profile.maturedInstallments());
    assertEquals(2, profile.installmentsPaidOnTime());
    assertEquals(new BigDecimal("0.6667"), profile.onTimePaymentRate());
    assertEquals(1, profile.maxObservedDpd());
    // 66.67 * 0.90 = 60.00
    assertEquals(new BigDecimal("60.00"), CreditBehaviorFeatureService.calculateScore(profile));
  }

  @Test
  void unpaidInstallmentDueYesterdayHasDpdOneAndIsNotCountedAsOnTime() {
    var list = List.of(
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 1, BASE_DATE.minusMonths(2), BASE_DATE.minusMonths(2), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 2, BASE_DATE.minusMonths(1), BASE_DATE.minusMonths(1), 0),
        new CreditBehaviorFeatureService.MaturedInstallment("c1", 3, BASE_DATE.minusDays(1), null, 1));
    var profile = CreditBehaviorFeatureService.calculate(1, list);
    assertEquals(3, profile.maturedInstallments());
    assertEquals(2, profile.installmentsPaidOnTime());
    assertEquals(new BigDecimal("0.6667"), profile.onTimePaymentRate());
    assertEquals(1, profile.maxObservedDpd());
  }

  @Test
  void dpdBracketBoundariesTest() {
    assertEquals(new BigDecimal("1.00"), CreditBehaviorFeatureService.dpdFactor(0));
    assertEquals(new BigDecimal("0.90"), CreditBehaviorFeatureService.dpdFactor(1));
    assertEquals(new BigDecimal("0.90"), CreditBehaviorFeatureService.dpdFactor(7));
    assertEquals(new BigDecimal("0.70"), CreditBehaviorFeatureService.dpdFactor(8));
    assertEquals(new BigDecimal("0.70"), CreditBehaviorFeatureService.dpdFactor(30));
    assertEquals(new BigDecimal("0.40"), CreditBehaviorFeatureService.dpdFactor(31));
    assertEquals(new BigDecimal("0.40"), CreditBehaviorFeatureService.dpdFactor(60));
    assertEquals(new BigDecimal("0.20"), CreditBehaviorFeatureService.dpdFactor(61));
    assertEquals(new BigDecimal("0.20"), CreditBehaviorFeatureService.dpdFactor(120));
  }
}

