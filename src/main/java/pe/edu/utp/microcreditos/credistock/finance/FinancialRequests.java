package pe.edu.utp.microcreditos.credistock.finance;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

public final class FinancialRequests {
  private FinancialRequests() {}

  public record Simulation(
      @NotBlank @Size(max = 80) String commerceId,
      @Size(max = 80) String intentId,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,80}") String requestKey,
      @NotNull @Valid FinancialEngine.Terms terms) {}

  public enum Component {
    PRINCIPAL,
    INTERES,
    MORA,
    AJUSTE
  }

  public record Entry(
      @NotNull Component component,
      @NotNull @Digits(integer = 7, fraction = 2) BigDecimal delta,
      @NotNull LocalDate valueDate,
      @NotBlank @Pattern(regexp = "SIM-[A-Za-z0-9_-]{1,96}") String reference,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,80}") String requestKey) {}

  public record Reversal(
      @NotNull @DecimalMin("0.01") @DecimalMax("1000000") @Digits(integer = 7, fraction = 2)
          BigDecimal amount,
      @NotNull LocalDate valueDate,
      @NotBlank @Pattern(regexp = "SIM-[A-Za-z0-9_-]{1,96}") String reference,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,80}") String requestKey) {}
}
