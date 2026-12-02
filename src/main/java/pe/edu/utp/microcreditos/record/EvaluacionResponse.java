package pe.edu.utp.microcreditos.record;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class EvaluacionResponse {

    private Long idEvaluacion;
    private Double capacidadPago;
    private Integer puntajeRiesgo;
    private String decision;
    private Double montoAprobado;
    private Integer plazoAprobadoMeses;
    private String codigoAnalista;
    private String nombreAnalista;
}
