package pe.edu.utp.microcreditos.record;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.edu.utp.microcreditos.model.enums.TipoCuenta;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CuentaBancariaResponse {

    private Long idCuenta;
    private String banco;
    private String numeroCuenta;
    private String cci;
    private TipoCuenta tipoCuenta;
    private Long idCliente;
    private String nombreCliente;
}