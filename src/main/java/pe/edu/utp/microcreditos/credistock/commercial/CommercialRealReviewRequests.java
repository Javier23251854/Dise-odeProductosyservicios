package pe.edu.utp.microcreditos.credistock.commercial;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;

public final class CommercialRealReviewRequests {
  private CommercialRealReviewRequests() {}
  public record CommerceReview(@NotNull @Min(0) Long expectedVersion,
      @NotBlank @Size(max=100) String evidenceRef, @AssertTrue boolean documentsReviewed) {}
  public record Account(@NotNull @Min(0) Long expectedVersion,
      @NotBlank @Pattern(regexp="[0-9]{11}") String holderRuc,
      @NotBlank @Pattern(regexp="[0-9]{8,34}") String accountNumber) {}
  public record SupplierReview(@NotNull @Min(0) Long expectedVersion,
      @NotBlank @Size(max=100) String identityRef, @NotBlank @Size(max=100) String taxRef,
      @NotBlank @Size(max=100) String authorityRef, @NotBlank @Size(max=100) String accountRef,
      @NotBlank @Size(max=100) String agreementRef, @NotBlank @Size(max=100) String refundRef,
      @AssertTrue boolean documentsReviewed) {}
  public record ItemReview(@NotNull @Min(0) Long expectedVersion,
      @NotBlank @Size(max=100) String priceEvidenceRef, @NotBlank @Size(max=100) String stockEvidenceRef,
      @AssertTrue boolean documentsReviewed) {}
  public record ItemRefresh(@NotNull @Min(0) Long expectedVersion,
      @NotNull @DecimalMin("0.01") @Digits(integer=9,fraction=2) BigDecimal priceNet,
      @NotNull @DecimalMin("0") @DecimalMax("1") @Digits(integer=1,fraction=6) BigDecimal taxRate,
      @NotNull @DecimalMin("0") @DecimalMax("1") @Digits(integer=1,fraction=6) BigDecimal discountRate,
      @NotNull @DecimalMin("0") @Digits(integer=12,fraction=0) BigDecimal stockBase,
      @NotNull Instant validUntil, @NotBlank @Size(max=100) String priceEvidenceRef,
      @NotBlank @Size(max=100) String stockEvidenceRef) {}
  public record Operator(@NotBlank @Size(max=36) String accountId,
      @NotNull @Min(0) Long expectedSupplierVersion) {}
}
