package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.record.TipoCreditoRequest;
import pe.edu.utp.microcreditos.record.TipoCreditoResponse;

import java.util.List;

public interface TipoCreditoService {

    List<TipoCreditoResponse> listarTiposCredito();

    TipoCreditoResponse obtenerTipoCreditoPorId(Long id);

    boolean validarCondiciones(Long idTipoCredito, Double monto, Integer plazoMeses);

    TipoCreditoResponse crearTipoCredito(TipoCreditoRequest request);

    TipoCreditoResponse actualizarTipoCredito(Long id, TipoCreditoRequest request);
}