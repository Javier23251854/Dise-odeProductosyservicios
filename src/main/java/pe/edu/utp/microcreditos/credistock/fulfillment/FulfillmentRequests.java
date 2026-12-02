package pe.edu.utp.microcreditos.credistock.fulfillment;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public final class FulfillmentRequests {
  private FulfillmentRequests() {}

  public record Open(@NotBlank @Size(max = 80) String creditId) {}

  public enum MovementKind {
    DESPACHO,
    ACEPTACION,
    RECHAZO,
    DEVOLUCION,
    RETORNO_PROVEEDOR
  }

  public record Movement(
      @Min(0) long expectedVersion,
      @Min(1) int line,
      @NotNull MovementKind kind,
      @NotNull @DecimalMin("0.001") @Digits(integer = 8, fraction = 3) BigDecimal quantity,
      @NotBlank @Pattern(regexp = "SIM-[A-Za-z0-9_-]{1,96}") String evidenceRef,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}

  public record Dispute(
      @Min(0) long expectedVersion,
      @Min(0) int line,
      @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal amount,
      @NotBlank @Pattern(regexp = "SIM-[A-Za-z0-9_-]{1,96}") String reason,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}

  public record Note(
      @Min(0) long expectedVersion,
      @NotBlank @Size(max = 80) String disputeId,
      @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal amount,
      @NotBlank @Pattern(regexp = "SIM-[A-Za-z0-9_-]{1,96}") String reference,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}

  public record Refund(
      @Min(0) long expectedVersion,
      @NotBlank @Size(max = 80) String noteId,
      @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal amount,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}

  public enum AdjustmentKind {
    REINTEGRO,
    COMPENSACION,
    REVERSO
  }

  public record Proposal(
      @Min(0) long expectedVersion,
      @NotBlank @Size(max = 80) String disputeId,
      @NotNull AdjustmentKind kind,
      @Size(max = 80) String sourceId,
      @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal amount,
      @NotBlank @Pattern(regexp = "SIM-[A-Za-z0-9_-]{1,96}") String reason,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}

  public record Accept(
      @Min(0) long expectedVersion,
      @NotBlank @Pattern(regexp = "[a-f0-9]{64}") String contentHash,
      @AssertTrue boolean accepted,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}

  public record Command(
      @Min(0) long expectedVersion,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}
}
