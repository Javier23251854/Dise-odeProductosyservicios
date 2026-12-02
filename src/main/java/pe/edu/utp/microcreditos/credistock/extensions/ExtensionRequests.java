package pe.edu.utp.microcreditos.credistock.extensions;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public interface ExtensionRequests {
  record RescheduleProposal(@NotBlank String creditId, @NotNull BigDecimal newPrincipal, @Min(1) int newInstallments, @NotBlank String proposalJson) {}
  record RescheduleAccept(@NotBlank String proposalId) {}
  
  record GuaranteeRegister(@NotBlank String creditId, @NotBlank String commerceId, @NotBlank @Pattern(regexp="PRENDA|HIPOTECA|AVAL") String type, @NotBlank String description, @NotNull BigDecimal appraisedValue, @NotBlank String evidenceJson) {}
  
  record ReplenishmentSuggest(@NotBlank String commerceId, @NotBlank String productRef, @Min(1) int quantity, @NotBlank String explanation) {}
}
