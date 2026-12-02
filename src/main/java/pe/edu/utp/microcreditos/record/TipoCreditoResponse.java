package pe.edu.utp.microcreditos.record;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class TipoCreditoResponse {

    private Long idTipoCredito;
    private String nombre;
    private String descripcion;
    private Double montoMinimo;
    private Double montoMaximo;
    private Double tasaInteresBase;
    private Integer plazoMinimoMeses;
    private Integer plazoMaximoMeses;
}