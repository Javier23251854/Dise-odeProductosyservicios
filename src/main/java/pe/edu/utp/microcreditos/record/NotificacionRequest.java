package pe.edu.utp.microcreditos.record;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.model.enums.TipoNotificacion;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class NotificacionRequest {

    @NotNull(message = "El ID del cliente es obligatorio")
    @Positive(message = "El ID del cliente debe ser positivo")
    private Long idCliente;

    @NotNull(message = "El ID de la cuota es obligatorio")
    @Positive(message = "El ID de la cuota debe ser positivo")
    private Long idCuota;

    @NotNull(message = "El tipo de notificación es obligatorio")
    private TipoNotificacion tipoNotificacion;

    @NotBlank(message = "El mensaje es obligatorio")
    @Size(max = 500, message = "El mensaje no puede superar los 500 caracteres")
    private String mensaje;
}
