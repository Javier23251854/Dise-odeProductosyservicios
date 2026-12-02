package pe.edu.utp.microcreditos.credistock.commercial;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;

public final class CommercialReferenceLinkRequests {
  private CommercialReferenceLinkRequests() {}

  public record SupplierLink(
      @NotBlank @Size(max=36) String supplierId,
      @NotBlank @Pattern(regexp="CO-[A-Z0-9-]{1,61}") String companyId,
      @NotNull @Min(0) Long expectedVersion,
      @NotBlank @Size(max=100) String identityRef) {}

  public record ItemLink(
      @NotBlank @Size(max=36) String supplierId,
      @NotNull @Min(0) Long expectedSupplierVersion,
      @NotBlank @Pattern(regexp="LIST-[A-Z0-9-]{1,59}") String listingId,
      @NotBlank @Size(max=40) String sku,
      @NotNull @DecimalMin("0.01") @Digits(integer=9,fraction=2) BigDecimal priceNet,
      @NotNull @DecimalMin("0") @DecimalMax("1") @Digits(integer=1,fraction=6) BigDecimal taxRate,
      @NotNull @DecimalMin("0") @DecimalMax("1") @Digits(integer=1,fraction=6) BigDecimal discountRate,
      @NotNull @DecimalMin("0") @Digits(integer=12,fraction=3) BigDecimal stockBase,
      @NotNull Instant validUntil,
      @NotBlank @Size(max=100) String priceEvidenceRef,
      @NotBlank @Size(max=100) String stockEvidenceRef) {}
}
