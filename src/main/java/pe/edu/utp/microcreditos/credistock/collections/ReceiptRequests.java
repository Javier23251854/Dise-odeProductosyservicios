package pe.edu.utp.microcreditos.credistock.collections;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

public final class ReceiptRequests {
  private ReceiptRequests() {}

  public record Bank(
      @NotBlank @Pattern(regexp = "SIM-[A-Za-z0-9_-]{1,76}") String bankRef,
      @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount,
      @NotBlank @Pattern(regexp = "PEN") String currency,
      @NotNull LocalDate valueDate,
      @NotBlank @Pattern(regexp = "PENDIENTE|CONFIRMADO|RECHAZADO") String state,
      @NotBlank @Pattern(regexp = "SIM-[A-Za-z0-9_-]{1,76}") String payerReference,
      boolean thirdParty,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}

  public record Notice(
      @NotBlank @Pattern(regexp = "SIM-[A-Za-z0-9_-]{1,76}") String bankRef,
      @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount,
      @NotBlank @Pattern(regexp = "PEN") String currency,
      @NotNull LocalDate valueDate,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}

  public record Resolve(
      @NotBlank String bankRef,
      @NotBlank @Pattern(regexp = "[a-f0-9]{64}") String bankHash,
      @NotBlank @Pattern(regexp = "CONFIRMADO|RECHAZADO") String state,
      @NotBlank @Size(min = 8, max = 300) String reason,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}

  public record Reconcile(
      @NotBlank String bankRef,
      @NotBlank @Pattern(regexp = "[a-f0-9]{64}") String bankHash,
      @NotBlank @Size(max = 36) String noticeId,
      @Size(max = 36) String servicingId,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}
}
