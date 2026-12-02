package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.record.GarantiaRequest;
import pe.edu.utp.microcreditos.record.GarantiaResponse;

import java.util.List;

public interface GarantiaService {

    GarantiaResponse registrarGarantia(GarantiaRequest request);

    GarantiaResponse obtenerGarantiaPorId(Long id);

    List<GarantiaResponse> listarGarantiasPorCredito(Long idCredito);

    GarantiaResponse actualizarValorGarantia(Long id, Double nuevoValor);

    GarantiaResponse liberarGarantia(Long id);
}