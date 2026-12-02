package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.record.CuentaBancariaRequest;
import pe.edu.utp.microcreditos.record.CuentaBancariaResponse;

import java.util.List;

public interface CuentaBancariaService {

    CuentaBancariaResponse registrarCuenta(CuentaBancariaRequest request);

    CuentaBancariaResponse obtenerCuentaPorId(Long idCuenta);

    List<CuentaBancariaResponse> listarCuentasPorCliente(Long idCliente);

    CuentaBancariaResponse actualizarCuenta(Long idCuenta, CuentaBancariaRequest request);
}