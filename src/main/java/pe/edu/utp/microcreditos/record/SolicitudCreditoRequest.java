package pe.edu.utp.microcreditos.record;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class SolicitudCreditoRequest {

    @NotNull(message = "El ID del cliente es obligatorio")
    @Positive(message = "El ID del cliente debe ser positivo")
    private Long idCliente;

    @NotNull(message = "El ID del tipo de crédito es obligatorio")
    @Positive(message = "El ID del tipo de crédito debe ser positivo")
    private Long idTipoCredito;

    @NotNull(message = "El ID de la sede es obligatorio")
    @Positive(message = "El ID de la sede debe ser positivo")
    private Long idSede;

    @NotNull(message = "El monto solicitado es obligatorio")
    @Positive(message = "El monto solicitado debe ser mayor a cero")
    private Double montoSolicitado;

    @NotNull(message = "El plazo es obligatorio")
    @Min(value = 1, message = "El plazo debe ser de al menos 1 mes")
    @Max(value = 120, message = "El plazo no puede superar los 120 meses")
    private Integer plazoMeses;

    @NotBlank(message = "El motivo de la solicitud es obligatorio")
    @Size(max = 250, message = "El motivo no puede superar los 250 caracteres")
    private String motivo;
}
