package pe.edu.utp.microcreditos.credistock.billing;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
public interface BillingRequests {
  record EventCreate(@NotBlank String commerceId, @NotBlank String eventType, @NotNull BigDecimal quantity) {}
}
