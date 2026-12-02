package pe.edu.utp.microcreditos.credistock.disbursement;

import jakarta.validation.constraints.*;

public final class CreditRequests {
  private CreditRequests() {}

  public record Offer(
      @NotBlank @Size(max = 80) String evaluationId,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}

  public record Accept(
      @Min(0) long expectedVersion,
      @NotBlank @Pattern(regexp = "[a-f0-9]{64}") String contractHash,
      @AssertTrue boolean accepted,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}

  public record Command(
      @Min(0) long expectedVersion,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}

  public enum Scenario {
    EXITO,
    RECHAZO,
    RESPUESTA_PERDIDA,
    TIMEOUT_SIN_REGISTRO,
    PENDIENTE
  }

  public record Dispatch(@NotNull Scenario scenario) {}

  public record Resolve(@NotNull @Pattern(regexp = "CONFIRMADO|RECHAZADO") String status) {}
}
