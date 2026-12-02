package pe.edu.utp.microcreditos.credistock.commercial;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;

public final class CommercialRequests {
  private CommercialRequests() {}

  public record Commerce(
      @NotBlank @Size(max = 36) String ownerAccountId,
      @NotBlank @Size(max = 100) String name,
      @NotBlank @Size(max = 80) String activity,
      @NotBlank @Size(max = 100) String representationRef) {}

  public record CommerceEdit(
      @NotNull @Min(0) Long expectedVersion,
      @NotBlank @Size(max = 100) String name,
      @NotBlank @Size(max = 80) String activity,
      @NotBlank @Size(max = 100) String representationRef) {}

  // Empty string explicitly means not declared. Missing fields must not erase data.
  public record EconomicProfileEdit(
      @NotNull @Min(0) Long expectedRevision,
      @NotNull @Pattern(regexp = "(?:[0-9]{1,15}(?:\\.[0-9]{1,4})?)?") String monthlySales,
      @NotNull @Pattern(regexp = "[0-9]{0,10}") String businessAgeMonths,
      @NotNull @Pattern(regexp = "(?:[0-9]{1,15}(?:\\.[0-9]{1,4})?)?") String operatingExpenses,
      @NotNull @Pattern(regexp = "(?:[0-9]{1,15}(?:\\.[0-9]{1,4})?)?") String externalDebt) {}

  public record Version(@NotNull @Min(0) Long expectedVersion) {}

  public record Supplier(
      @NotBlank @Size(max = 100) String name,
      @NotBlank @Size(max = 80) String taxReference,
      @NotBlank @Size(max = 100) String agreementRef,
      @NotNull LocalDate agreementFrom,
      @NotNull LocalDate agreementUntil,
      @NotBlank @Size(max = 100) String refundRef) {}

  public record SupplierEdit(
      @NotNull @Min(0) Long expectedVersion, @NotNull @Valid Supplier supplier) {}

  public record Bank(
      @NotNull @Min(0) Long expectedVersion,
      @NotBlank @Size(max = 80) String holderReference,
      @NotBlank @Pattern(regexp = "SIM-CTA-[A-Za-z0-9-]{1,60}") String accountNumber,
      @NotBlank @Pattern(regexp = "PEN") String currency) {}

  public record ValidateSupplier(
      @NotNull @Min(0) Long expectedVersion,
      @NotBlank @Size(max = 100) String taxEvidence,
      @NotBlank @Size(max = 100) String authorityEvidence,
      @NotBlank @Size(max = 100) String accountEvidence,
      @NotBlank @Size(max = 100) String refundEvidence) {}

  public record Assign(@NotBlank @Size(max = 36) String accountId) {}

  public record Catalog(
      @NotBlank @Size(max = 40) String sku,
      @NotBlank @Size(max = 100) String name,
      @NotBlank @Pattern(regexp = "NIU|KGM") String baseUnit,
      @NotBlank @Pattern(regexp = "UNIDAD|CAJA|BOLSA|PAQUETE") String presentation,
      @NotNull @DecimalMin("0.001") @Digits(integer = 6, fraction = 3) BigDecimal unitsPerPack,
      @NotNull @DecimalMin("0.00") @Digits(integer = 9, fraction = 2) BigDecimal priceNet,
      @NotNull @DecimalMin("0") @DecimalMax("1") @Digits(integer = 1, fraction = 6)
          BigDecimal taxRate,
      @NotNull @DecimalMin("0") @DecimalMax("1") @Digits(integer = 1, fraction = 6)
          BigDecimal discountRate,
      @NotNull Boolean eligible,
      @NotNull @DecimalMin("0.000") @Digits(integer = 12, fraction = 3) BigDecimal stockBase,
      @NotNull Instant validUntil) {}

  public record CatalogEdit(@NotNull @Min(0) Long expectedVersion, @NotNull @Valid Catalog item) {}

  public record OrderLine(
      @NotBlank @Size(max = 36) String productId,
      @NotNull @Min(0) Long catalogVersion,
      @NotNull @DecimalMin("0.001") @Digits(integer = 6, fraction = 3) BigDecimal quantity,
      @NotBlank @Pattern(regexp = "UNIDAD|CAJA|BOLSA|PAQUETE") String presentation) {}

  public record Order(
      @NotBlank @Size(max = 36) String commerceId,
      @NotBlank @Size(max = 36) String supplierId,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey,
      @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2)
          BigDecimal declaredContribution,
      @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal shipping,
      @NotEmpty @Size(max = 50) List<@NotNull @Valid OrderLine> lines) {}

  public record Revise(@NotNull @Min(1) Long expectedRevision, @NotNull @Valid Order order) {}

  public record Command(@NotNull @Min(1) Long expectedRevision, @Size(max = 100) String reason) {}

  public record Receipt(
      @NotNull @Min(1) Long expectedRevision, @NotBlank @Size(max = 100) String reference) {}

  public record ApplyReceipt(
      @NotNull @Min(1) Long expectedRevision, @NotBlank @Size(max = 36) String receiptId) {}

  public record Intent(
      @NotNull @Min(1) Long expectedRevision,
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey) {}

  public record Source(
      @NotBlank @Size(max = 36) String supplierId,
      @NotBlank @Size(max = 100) String name,
      @NotBlank @Pattern(regexp = "COMPRAS_OBSERVADAS|VENTAS_DECLARADAS|CAJA_ESTIMADA")
          String nature,
      @NotBlank @Size(max = 100) String permissionRef,
      @NotNull LocalDate validFrom,
      @NotNull LocalDate validUntil,
      @NotEmpty @Size(max = 100) List<@NotBlank @Size(max = 36) String> commerceIds) {}

  // Faltantes semánticos se registran por fila, sin inventar ceros ni fechas.
  public record HistoryRow(
      @Size(max = 36) String commerceId,
      @Size(max = 80) String externalId,
      @Size(max = 20) String type,
      @Size(max = 20) String date,
      @Digits(integer = 10, fraction = 2) BigDecimal amount,
      @Size(max = 3) String currency,
      @Size(max = 80) String originalExternalId) {}

  public record Import(
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String requestKey,
      @NotEmpty @Size(max = 500) List<@NotNull @Valid HistoryRow> rows) {}
}
