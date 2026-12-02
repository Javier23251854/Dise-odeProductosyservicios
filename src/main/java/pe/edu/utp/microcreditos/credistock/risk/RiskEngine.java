package pe.edu.utp.microcreditos.credistock.risk;

import jakarta.validation.constraints.*;
import java.math.*;
import java.time.LocalDate;
import java.util.*;
import pe.edu.utp.microcreditos.credistock.finance.FinancialEngine;

/** Experimental deterministic rules, not a probability of default or automatic approval. */
public final class RiskEngine {
  private RiskEngine() {}

  public static final String POLICY = "CS-EVAL-SIM-1";

  public enum IdentityCheck {
    VERIFICADO_SIMULACION,
    PENDIENTE,
    FALLO_TECNICO
  }

  public enum FraudCheck {
    SIN_ALERTAS_SIMULACION,
    ALERTA,
    PENDIENTE,
    FALLO_TECNICO
  }

  public enum Nature {
    DECLARADO,
    ESTIMADO
  }

  public record Period(
      @Min(1) @Max(120) int installment,
      @DecimalMin("0") @DecimalMax("1000000") @Digits(integer = 7, fraction = 2) BigDecimal income,
      @DecimalMin("0") @DecimalMax("1000000") @Digits(integer = 7, fraction = 2)
          BigDecimal operatingCosts,
      @DecimalMin("0") @DecimalMax("1000000") @Digits(integer = 7, fraction = 2)
          BigDecimal householdCosts,
      @DecimalMin("0") @DecimalMax("1000000") @Digits(integer = 7, fraction = 2)
          BigDecimal otherDebt,
      @Pattern(regexp = "SIM-[A-Za-z0-9_-]{1,96}") String evidenceRef,
      Nature nature) {}

  public record Input(
      FinancialEngine.Schedule schedule,
      List<Period> periods,
      IdentityCheck identity,
      FraudCheck fraud,
      String identityRef,
      String fraudRef,
      boolean eligible,
      List<String> eligibilityIssues,
      BigDecimal lineAvailable,
      BigDecimal poolAvailable,
      List<BigDecimal> committedService,
      int historyFacts,
      LocalDate cutoff) {}

  public record Capacity(
      int installment,
      LocalDate dueDate,
      BigDecimal completeInstallment,
      BigDecimal income,
      BigDecimal expenses,
      BigDecimal otherDebt,
      BigDecimal committedInstallments,
      BigDecimal netCash,
      BigDecimal coverage,
      String quality) {}

  public record Result(
      String policyId,
      String recommendation,
      Integer experimentalScore,
      String scoreScope,
      List<String> reasons,
      List<Capacity> periods,
      BigDecimal minimumCoverage,
      boolean approvable) {}

  public static Result evaluate(Input in) {
    var reasons = new ArrayList<String>();
    var rows = new ArrayList<Capacity>();
    if (!in.eligible()) reasons.addAll(in.eligibilityIssues());
    boolean technical =
        in.identity() == IdentityCheck.FALLO_TECNICO || in.fraud() == FraudCheck.FALLO_TECNICO;
    boolean identity =
        in.identity() == IdentityCheck.VERIFICADO_SIMULACION && present(in.identityRef());
    boolean fraud = in.fraud() == FraudCheck.SIN_ALERTAS_SIMULACION && present(in.fraudRef());
    if (technical) reasons.add("FALLO_TECNICO_REQUIERE_RUTA_ALTERNATIVA");
    if (!identity) reasons.add("IDENTIDAD_SIN_EVIDENCIA_VERIFICADA_SIMULACION");
    if (!fraud)
      reasons.add(
          in.fraud() == FraudCheck.ALERTA
              ? "ALERTA_REQUIERE_REVISION_NO_ES_IMPAGO"
              : "CONTROL_FRAUDE_PENDIENTE");
    Map<Integer, Period> facts = new HashMap<>();
    for (var p : in.periods()) {
      if (p.installment() < 1
          || p.installment() > in.schedule().installments().size()
          || facts.put(p.installment(), p) != null)
        throw new IllegalArgumentException("Periodo duplicado o ajeno al cronograma");
    }
    BigDecimal minimum = null;
    boolean complete = true, sufficient = true;
    for (var quota : in.schedule().installments()) {
      var p = facts.get(quota.number());
      if (p == null
          || p.income() == null
          || p.operatingCosts() == null
          || p.householdCosts() == null
          || p.otherDebt() == null
          || !present(p.evidenceRef())
          || p.nature() == null) {
        complete = false;
        reasons.add("CAJA_INCOMPLETA_CUOTA_" + quota.number());
        rows.add(
            new Capacity(
                quota.number(),
                quota.dueDate(),
                quota.payment(),
                p == null ? null : p.income(),
                null,
                p == null ? null : p.otherDebt(),
                in.committedService().get(quota.number() - 1),
                null,
                null,
                "INCOMPLETO"));
        continue;
      }
      BigDecimal expenses = p.operatingCosts().add(p.householdCosts()),
          net = p.income().subtract(expenses).subtract(p.otherDebt());
      if (net.compareTo(
              quota
                  .payment()
                  .add(in.committedService().get(quota.number() - 1))
                  .multiply(new BigDecimal("1.25")))
          < 0) sufficient = false;
      BigDecimal coverage =
          net.divide(
              quota.payment().add(in.committedService().get(quota.number() - 1)),
              12,
              RoundingMode.HALF_UP);
      minimum = minimum == null ? coverage : minimum.min(coverage);
      rows.add(
          new Capacity(
              quota.number(),
              quota.dueDate(),
              quota.payment(),
              p.income(),
              expenses,
              p.otherDebt(),
              in.committedService().get(quota.number() - 1),
              net,
              coverage,
              p.nature().name()));
    }
    if (in.historyFacts() == 0)
      reasons.add("SIN_HECHOS_COMERCIALES_EN_VENTANA_NO_EQUIVALE_A_CERO_VENTAS");
    boolean capacity = complete && minimum != null && sufficient;
    if (complete && !capacity) reasons.add("COBERTURA_MENOR_A_1_25_REQUIERE_REVISION");
    boolean available =
        in.lineAvailable().min(in.poolAvailable()).compareTo(in.schedule().terms().principal())
            >= 0;
    if (!available) reasons.add("DISPONIBILIDAD_INSUFICIENTE_AL_CORTE");
    String recommendation =
        technical
            ? "OBSERVAR_TECNICA"
            : !in.eligible()
                ? "NO_ELEGIBLE"
                : !complete || !identity || !fraud
                    ? "OBSERVAR_DATOS"
                    : !capacity
                        ? "REVISAR_CAPACIDAD"
                        : !available ? "ESPERAR_DISPONIBILIDAD" : "APTO_PARA_REVISION";
    Integer score =
        complete && minimum != null
            ? minimum
                .max(BigDecimal.ZERO)
                .multiply(new BigDecimal("50"))
                .min(new BigDecimal("100"))
                .setScale(0, RoundingMode.DOWN)
                .intValue()
            : null;
    return new Result(
        POLICY,
        recommendation,
        score,
        "INDICE_EXPERIMENTAL_DE_COBERTURA_DE_CAJA; NO_PD; IDENTIDAD_NO_SUMA_PUNTOS",
        List.copyOf(reasons),
        List.copyOf(rows),
        complete ? minimum : null,
        identity && fraud && in.eligible() && capacity && available && !technical);
  }

  private static boolean present(String s) {
    return s != null && s.startsWith("SIM-");
  }
}
