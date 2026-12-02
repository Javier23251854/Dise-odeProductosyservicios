package pe.edu.utp.microcreditos.record;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.model.enums.EstadoGarantia;
import pe.edu.utp.microcreditos.model.enums.TipoGarantia;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class GarantiaResponse {
    private Long idGarantia;
    private TipoGarantia tipoGarantia;
    private String descripcion;
    private Double valorComercial;
    private EstadoGarantia estadoGarantia;
    private Long idCredito;
    private String numeroCredito;
}