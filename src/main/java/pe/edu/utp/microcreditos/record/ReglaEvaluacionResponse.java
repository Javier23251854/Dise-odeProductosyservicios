package pe.edu.utp.microcreditos.record;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.model.enums.EstadoRegla;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ReglaEvaluacionResponse {

    private Long idReglaEvaluacion;
    private String nombreRegla;
    private String descripcion;
    private Double ingresoMinimo;
    private Integer puntajeMinimo;
    private Double deudaMaximaPermitida;
    private Integer edadMinima;
    private Integer edadMaxima;
    private EstadoRegla estadoRegla;
    private String nombreTipoCredito;
}
