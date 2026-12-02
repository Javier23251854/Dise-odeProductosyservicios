package pe.edu.utp.microcreditos.record;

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
public class PagoRequest {

    @NotNull(message = "El ID de la cuota es obligatorio")
    @Positive(message = "El ID de la cuota debe ser positivo")
    private Long idCuota;

    @NotNull(message = "El monto pagado es obligatorio")
    @Positive(message = "El monto pagado debe ser mayor a cero")
    private Double montoPagado;

    @NotBlank(message = "El medio de pago es obligatorio")
    @Size(max = 50, message = "El medio de pago no puede superar los 50 caracteres")
    private String medioPago;

    @NotBlank(message = "El número de operación es obligatorio")
    @Size(max = 80, message = "El número de operación no puede superar los 80 caracteres")
    private String numeroOperacion;

    @Size(max = 250, message = "La observación no puede superar los 250 caracteres")
    private String observacion;
}
