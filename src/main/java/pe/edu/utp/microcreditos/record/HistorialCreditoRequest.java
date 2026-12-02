package pe.edu.utp.microcreditos.record;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.model.enums.CalificacionHistorial;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class HistorialCreditoRequest {

    @NotNull(message = "El ID del cliente es obligatorio")
    @Positive(message = "El ID del cliente debe ser positivo")
    private Long idCliente;

    @NotBlank(message = "La entidad consultada es obligatoria")
    @Size(
            max = 100,
            message = "La entidad consultada no puede "
                    + "superar 100 caracteres"
    )
    private String entidadConsultada;

    @NotNull(message = "La calificación es obligatoria")
    private CalificacionHistorial calificacion;

    @NotNull(message = "La deuda vigente es obligatoria")
    @PositiveOrZero(
            message = "La deuda vigente no puede ser negativa"
    )
    private Double deudaVigente;

    @NotNull(message = "La deuda atrasada es obligatoria")
    @PositiveOrZero(
            message = "La deuda atrasada no puede ser negativa"
    )
    private Double deudaAtrasada;
}

