package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.record.EvaluacionResponse;

public interface EvaluacionCreditoService {

    EvaluacionResponse evaluarSolicitud(Long idSolicitud);

    EvaluacionResponse obtenerEvaluacionPorSolicitud(Long idSolicitud);

    EvaluacionResponse registrarResultadoEvaluacion(Long idSolicitud);
}
