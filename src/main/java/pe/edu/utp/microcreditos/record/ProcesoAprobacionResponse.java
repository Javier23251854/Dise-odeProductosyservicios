package pe.edu.utp.microcreditos.record;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ProcesoAprobacionResponse {

    private Long idSolicitud;
    private String estadoSolicitud;
    private EvaluacionResponse evaluacion;
    private CreditoResponse credito;
    private CronogramaResponse cronograma;
    private String mensaje;
}