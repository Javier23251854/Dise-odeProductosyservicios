package pe.edu.utp.microcreditos.credistock.state;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public interface StateRequests {

  // DISPUTA
  record DisputaOpen(@NotBlank String ticketId, @NotBlank String accountId) {}
  record DisputaTransition(@NotBlank String disputeId,
      @NotBlank @Pattern(regexp = "EN_INVESTIGACION|RESUELTA|CERRADA") String newStatus,
      String resolution) {}

  // REINTEGRO
  record ReintegroCreate(@NotBlank String accountId, String disputeId,
      @NotNull BigDecimal amount) {}
  record ReintegroTransition(@NotBlank String reintegroId,
      @NotBlank @Pattern(regexp = "AUTORIZADO|ENVIADO|RESULTADO_DESCONOCIDO|CONFIRMADO|RECHAZADO") String newStatus) {}

  // RESERVA
  record ReservaCreate(@NotBlank String accountId, @NotNull BigDecimal amount,
      @Min(1) long ttlSeconds) {}

  // IDENTIDAD (transiciones internas que el sistema puede forzar)
  record IdentidadTransition(@NotBlank String verificationId,
      @NotBlank @Pattern(regexp = "EN_REVISION|OBSERVADA|VERIFICADA|REVERIFICACION_REQUERIDA") String newStatus,
      String note) {}

  // POLITICA
  record PoliticaCreate(@NotBlank @Size(max=30) String versionTag,
      @NotNull java.util.Map<String, Object> policy) {}
  record PoliticaTransition(@NotBlank String politicaId,
      @NotBlank @Pattern(regexp = "EN_REVISION|APROBADA|RETIRADA") String newStatus) {}
}
