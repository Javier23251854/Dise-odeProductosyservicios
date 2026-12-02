package pe.edu.utp.microcreditos.credistock.collateral;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
public interface CollateralRequests {
    record Register(@NotBlank String commerceId, @NotBlank String description, @NotNull @Min(0) BigDecimal valuation) {}
    record Link(@NotBlank String collateralId, @NotBlank String creditId) {}
    record Command(@NotBlank String note) {}
}
