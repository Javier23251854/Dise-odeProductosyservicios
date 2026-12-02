package pe.edu.utp.microcreditos.credistock.servicing;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

public final class ServicingRequests {
  private ServicingRequests() {}

  public record Open(
      @NotBlank String creditId,
      @NotNull @DecimalMin("0") @DecimalMax("1") @Digits(integer = 1, fraction = 12)
          BigDecimal nominalLateRate) {}

  public record Accept(
      @Min(0) long expectedVersion,
      @NotBlank @Pattern(regexp = "[a-f0-9]{64}") String contentHash,
      @AssertTrue boolean accepted,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}

  public record Reconcile(
      @Min(0) long expectedVersion,
      @NotNull LocalDate asOf,
      @NotBlank @Pattern(regexp = "[a-f0-9]{64}") String sourceHash,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}

  public record Apply(
      @NotBlank String receiptRef,
      @NotBlank @Pattern(regexp = "[a-f0-9]{64}") String receiptHash,
      @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount,
      @NotNull LocalDate valueDate,
      @NotBlank @Pattern(regexp = "NORMAL|PREPAGO_CUOTA|PREPAGO_PLAZO|ADELANTO") String choice,
      @Min(0) long expectedVersion,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}

  public record Reverse(
      @NotBlank String applicationId,
      @NotBlank @Size(min = 8, max = 300) String reason,
      @Min(0) long expectedVersion,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}

  public record CorrectDate(
      @NotBlank String applicationId,
      @NotNull LocalDate newDate,
      @NotBlank @Size(min = 8, max = 300) String reason,
      @Min(0) long expectedVersion,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}

  
  public record UpgradePolicy(
      @jakarta.validation.constraints.NotBlank String targetPolicy,
      @jakarta.validation.constraints.Min(0) long expectedVersion,
      @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}

  public record Close(
      @Min(0) long expectedVersion,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}
}
