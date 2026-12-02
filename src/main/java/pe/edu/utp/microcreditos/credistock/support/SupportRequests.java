package pe.edu.utp.microcreditos.credistock.support;
import jakarta.validation.constraints.*;
public interface SupportRequests {
  record TicketCreate(
      @NotBlank String accountId, 
      String creditId, 
      @NotBlank @Pattern(regexp = "CLAIM|RECTIFICATION|CERTIFICATE|INQUIRY") String type, 
      @NotBlank @Size(max=200) String subject,
      String evidenceJson,
      String contactChannel,
      long dueDate) {}
      
  record TicketResolve(@NotBlank String resolution) {}
  
  record CollectionNotice(
      @NotBlank String creditId,
      String ticketId,
      @NotBlank @Pattern(regexp = "SIMULADO|ENVIADO|ENTREGADO|INVALIDADO") String status,
      @NotNull java.math.BigDecimal amountDue) {}
}
