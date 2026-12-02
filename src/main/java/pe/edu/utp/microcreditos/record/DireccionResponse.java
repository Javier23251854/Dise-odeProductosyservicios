package pe.edu.utp.microcreditos.record;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class DireccionResponse {
    private Long idDireccion;
    private String departamento;
    private String provincia;
    private String distrito;
    private String direccionDetalle;
    private String referencia;
}