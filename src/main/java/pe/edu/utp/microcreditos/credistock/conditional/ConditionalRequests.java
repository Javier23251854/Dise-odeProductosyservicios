package pe.edu.utp.microcreditos.credistock.conditional;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

/** Internal domain commands; API exposure is intentionally postponed to M7. */
public final class ConditionalRequests {
  private ConditionalRequests() {}
  public record Propose(
      @NotBlank String evaluationId,
      @NotBlank @Pattern(regexp="[A-Za-z0-9_-]{8,80}") String requestKey) {}
  public record Accept(
      @Min(0) long expectedVersion,
      @NotBlank @Pattern(regexp="[a-f0-9]{64}") String contractHash,
      @AssertTrue boolean accepted,
      @NotBlank @Pattern(regexp="[A-Za-z0-9_-]{8,80}") String requestKey) {}
  public record Command(
      @Min(0) long expectedVersion,
      @NotBlank @Pattern(regexp="[A-Za-z0-9_-]{8,80}") String requestKey) {}
  public record GoodsOpen(
      @NotBlank @Pattern(regexp="[A-Za-z0-9_-]{8,80}") String requestKey) {}
  public enum MovementKind { DESPACHO, ACEPTACION, RECHAZO, RETORNO_PROVEEDOR }
  public record GoodsMovement(
      @Min(0) long expectedVersion,
      @Min(1) int line,
      @NotNull MovementKind kind,
      @NotNull @DecimalMin("0.001") @Digits(integer=15,fraction=3) BigDecimal quantity,
      @NotBlank @Pattern(regexp="SIM-[A-Za-z0-9_-]{1,96}") String evidenceRef,
      @NotBlank @Pattern(regexp="[A-Za-z0-9_-]{8,80}") String requestKey) {}
  /** M4 allocation is always tied to one immutable acceptance event. */
  public record Allocate(
      @NotBlank String acceptanceEventId,
      @NotNull @DecimalMin("0.001") @Digits(integer=15,fraction=3) BigDecimal quantity,
      @Min(0) long expectedVersion,
      @NotBlank @Pattern(regexp="[A-Za-z0-9_-]{8,80}") String requestKey) {}
  /** M5 authorization and submission have separate request keys and expected versions. */
  public record TrancheCommand(
      @Min(0) long expectedVersion,
      @NotBlank @Pattern(regexp="[A-Za-z0-9_-]{8,80}") String requestKey) {}
  public enum SimulatedBankOutcome { PENDIENTE, CONFIRMADO, RECHAZADO }
  public record SimulatedBankReceipt(
      @NotBlank String eventId,
      @NotNull SimulatedBankOutcome outcome,
      @NotBlank String externalRef) {}
  /** M6: explicit simulated installment payment, never a real bank charge. */
  public record TranchePayment(
      @Min(0) long expectedVersion,
      @NotNull @DecimalMin("0.01") @Digits(integer=15,fraction=2) BigDecimal amount,
      @NotBlank @Pattern(regexp="[A-Za-z0-9_-]{8,80}") String requestKey) {}
  /** C2.1: Post-disbursement return dispute tied to a funded tranche line. */
  public record TrancheDispute(
      @Min(1) int line,
      @NotNull @DecimalMin("0.001") @Digits(integer=15,fraction=3) BigDecimal quantity,
      @NotNull @DecimalMin("0.01") @Digits(integer=15,fraction=2) BigDecimal amount,
      @NotBlank String reason,
      @NotBlank @Pattern(regexp="[A-Za-z0-9_-]{8,80}") String requestKey) {}
  /** C2.1: Supplier refund note acknowledging goods return. */
  public record SupplierRefund(
      @NotNull @DecimalMin("0.01") @Digits(integer=15,fraction=2) BigDecimal amount,
      @NotBlank String reference,
      @NotBlank @Pattern(regexp="[A-Za-z0-9_-]{8,80}") String requestKey) {}
  /** C2.1: Simulated bank refund confirmation or rejection receipt. */
  public record SimulatedRefundReceipt(
      @NotBlank String eventId,
      @NotNull SimulatedBankOutcome outcome,
      @NotBlank String externalRef) {}
}
