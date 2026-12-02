package pe.edu.utp.microcreditos.credistock.identity;

import jakarta.validation.constraints.*;
import java.util.Map;

public interface IdentityRequests {
  record ProviderWebhook(
      @NotBlank String accountId,
      @NotBlank String providerRef,
      // Estados del DICCIONARIO_ESTADOS.md: el proveedor KYC notifica con VERIFICADA u OBSERVADA.
      @NotBlank @Pattern(regexp = "VERIFICADA|OBSERVADA") String status,
      @NotNull Map<String, Object> evidence,
      @NotBlank String requestKey) {}
}
