package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.record.ReglaEvaluacionRequest;
import pe.edu.utp.microcreditos.record.ReglaEvaluacionResponse;

import java.util.List;

public interface ReglaEvaluacionService {

    ReglaEvaluacionResponse crearRegla(ReglaEvaluacionRequest request);

    ReglaEvaluacionResponse obtenerReglaPorId(Long id);

    List<ReglaEvaluacionResponse> listarReglas();

    List<ReglaEvaluacionResponse> listarReglasPorTipoCredito(Long idTipoCredito);

    ReglaEvaluacionResponse actualizarRegla(Long id, ReglaEvaluacionRequest request);

    void eliminarRegla(Long id);
}