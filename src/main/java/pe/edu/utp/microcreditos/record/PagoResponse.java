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
public class PagoResponse {

    private Long idPago;
    private LocalDate fechaPago;
    private Double montoPagado;
    private Double montoAplicadoMora;
    private Double montoAplicadoInteres;
    private Double montoAplicadoCapital;
    private Double saldoPendienteCuota;
    private String medioPago;
    private String numeroOperacion;
    private Long idCuota;
    private String estadoCuota;
    private Long idCredito;
    private String numeroCredito;
    private Double saldoCapitalCredito;
    private String estadoCredito;
}