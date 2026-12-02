package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.record.CreditoResponse;
import pe.edu.utp.microcreditos.record.DesembolsoRequest;

import java.util.List;

public interface CreditoService {

    CreditoResponse generarCredito(Long idSolicitud);

    CreditoResponse obtenerCreditoPorId(Long id);

    CreditoResponse buscarPorNumeroCredito(String numeroCredito);

    CreditoResponse desembolsarCredito(Long idCredito);

    CreditoResponse desembolsarCredito(Long idCredito, DesembolsoRequest request);

    CreditoResponse actualizarEstadoCredito(Long idCredito, String estado);

    List<CreditoResponse> listarPorEstado(String estado);
}