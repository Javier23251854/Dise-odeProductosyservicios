package pe.edu.utp.microcreditos.record;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class DesembolsoResponse {

    private Long idDesembolso;
    private LocalDate fechaDesembolso;
    private Double montoDesembolsado;
    private String medioDesembolso;
    private String numeroOperacion;
    private String estadoDesembolso;
    private Long idCredito;
    private String numeroCredito;
    private Long idCuenta;
    private String numeroCuenta;
    private String tipoCuenta;
}
