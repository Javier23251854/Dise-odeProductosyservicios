package pe.edu.utp.microcreditos.record;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.model.enums.EstadoNotificacion;
import pe.edu.utp.microcreditos.model.enums.TipoNotificacion;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class NotificacionResponse {
    private Long idNotificacion;
    private LocalDate fechaNotificacion;
    private TipoNotificacion tipoNotificacion;
    private String mensaje;
    private EstadoNotificacion estadoNotificacion;
    private String nombreCliente;
    private Integer numeroCuota;
}