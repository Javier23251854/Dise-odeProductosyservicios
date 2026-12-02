package pe.edu.utp.microcreditos.record;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class EmpleoResponse {
    private Long idEmpleo;
    private String empresa;
    private String cargo;
    private String tipoContrato;
    private Integer antiguedadMeses;
    private Double sueldoMensual;
}