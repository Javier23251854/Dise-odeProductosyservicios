package pe.edu.utp.microcreditos.patron.facade;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.record.CreditoResponse;
import pe.edu.utp.microcreditos.record.CronogramaResponse;
import pe.edu.utp.microcreditos.record.EvaluacionResponse;
import pe.edu.utp.microcreditos.record.ProcesoAprobacionResponse;
import pe.edu.utp.microcreditos.record.SolicitudCreditoRequest;
import pe.edu.utp.microcreditos.record.SolicitudCreditoResponse;
import pe.edu.utp.microcreditos.service.CreditoService;
import pe.edu.utp.microcreditos.service.CronogramaPagoService;
import pe.edu.utp.microcreditos.service.EvaluacionCreditoService;
import pe.edu.utp.microcreditos.service.SolicitudCreditoService;

@Component
@RequiredArgsConstructor
public class ProcesoAprobacionFacade {

    private static final String DECISION_APROBADO = "APROBADO";
    private static final String DECISION_RECHAZADO = "RECHAZADO";

    private final SolicitudCreditoService solicitudCreditoService;
    private final EvaluacionCreditoService evaluacionCreditoService;
    private final CreditoService creditoService;
    private final CronogramaPagoService cronogramaPagoService;

    /**
     * Ejecuta el proceso completo dentro de una sola transacción.
     *
     * Si ocurre un error al crear el crédito o su cronograma, Spring revierte
     * la solicitud, la evaluación, el resultado, el crédito y las cuotas.
     *
     * Una evaluación rechazada no se considera un error técnico: se conserva
     * la solicitud y su resultado, pero no se genera crédito ni cronograma.
     */
    @Transactional
    public ProcesoAprobacionResponse procesarCreditoCompleto(
            SolicitudCreditoRequest request) {

        SolicitudCreditoResponse solicitudRegistrada =
                solicitudCreditoService.registrarSolicitud(request);

        Long idSolicitud = solicitudRegistrada.getIdSolicitud();

        evaluacionCreditoService.evaluarSolicitud(idSolicitud);

        EvaluacionResponse resultadoEvaluacion =
                evaluacionCreditoService.registrarResultadoEvaluacion(
                        idSolicitud
                );

        String decision = resultadoEvaluacion.getDecision();

        if (DECISION_RECHAZADO.equalsIgnoreCase(decision)) {
            SolicitudCreditoResponse solicitudActualizada =
                    solicitudCreditoService.obtenerSolicitudPorId(
                            idSolicitud
                    );

            return construirRespuestaRechazada(
                    solicitudActualizada,
                    resultadoEvaluacion
            );
        }

        if (!DECISION_APROBADO.equalsIgnoreCase(decision)) {
            throw new ReglaNegocioException(
                    "La evaluación no generó una decisión válida"
            );
        }

        CreditoResponse credito =
                creditoService.generarCredito(idSolicitud);

        CronogramaResponse cronograma =
                cronogramaPagoService.generarCronograma(
                        credito.getIdCredito()
                );

        SolicitudCreditoResponse solicitudActualizada =
                solicitudCreditoService.obtenerSolicitudPorId(
                        idSolicitud
                );

        return construirRespuestaAprobada(
                solicitudActualizada,
                resultadoEvaluacion,
                credito,
                cronograma
        );
    }

    private ProcesoAprobacionResponse construirRespuestaAprobada(
            SolicitudCreditoResponse solicitud,
            EvaluacionResponse evaluacion,
            CreditoResponse credito,
            CronogramaResponse cronograma) {

        ProcesoAprobacionResponse response =
                new ProcesoAprobacionResponse();

        response.setIdSolicitud(solicitud.getIdSolicitud());
        response.setEstadoSolicitud(solicitud.getEstadoSolicitud());
        response.setEvaluacion(evaluacion);
        response.setCredito(credito);
        response.setCronograma(cronograma);
        response.setMensaje(
                "Solicitud aprobada. Crédito y cronograma generados correctamente."
        );

        return response;
    }

    private ProcesoAprobacionResponse construirRespuestaRechazada(
            SolicitudCreditoResponse solicitud,
            EvaluacionResponse evaluacion) {

        ProcesoAprobacionResponse response =
                new ProcesoAprobacionResponse();

        response.setIdSolicitud(solicitud.getIdSolicitud());
        response.setEstadoSolicitud(solicitud.getEstadoSolicitud());
        response.setEvaluacion(evaluacion);
        response.setCredito(null);
        response.setCronograma(null);
        response.setMensaje(
                "Solicitud evaluada y rechazada. No se generó crédito ni cronograma."
        );

        return response;
    }
}