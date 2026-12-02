package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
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
import pe.edu.utp.microcreditos.patron.facade.ProcesoAprobacionFacade;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProcesoAprobacionFacadeTest {

    @Mock
    private SolicitudCreditoService solicitudCreditoService;

    @Mock
    private EvaluacionCreditoService evaluacionCreditoService;

    @Mock
    private CreditoService creditoService;

    @Mock
    private CronogramaPagoService cronogramaPagoService;

    @InjectMocks
    private ProcesoAprobacionFacade facade;

    @Test
    void procesarCreditoCompleto_aprobado() {
        SolicitudCreditoRequest request = crearRequest();
        SolicitudCreditoResponse solicitudPendiente =
                crearSolicitud(1L, "PENDIENTE");
        SolicitudCreditoResponse solicitudAprobada =
                crearSolicitud(1L, "APROBADA");

        EvaluacionResponse evaluacionCreada =
                crearEvaluacion(null);
        EvaluacionResponse evaluacionAprobada =
                crearEvaluacion("APROBADO");

        CreditoResponse credito = new CreditoResponse();
        credito.setIdCredito(10L);
        credito.setNumeroCredito("CRE-00010");
        credito.setEstadoCredito("APROBADO");

        CronogramaResponse cronograma = new CronogramaResponse();
        cronograma.setIdCronograma(20L);
        cronograma.setNumeroCuotas(12);
        cronograma.setEstadoCronograma("GENERADO");

        when(solicitudCreditoService.registrarSolicitud(request))
                .thenReturn(solicitudPendiente);
        when(evaluacionCreditoService.evaluarSolicitud(1L))
                .thenReturn(evaluacionCreada);
        when(evaluacionCreditoService.registrarResultadoEvaluacion(1L))
                .thenReturn(evaluacionAprobada);
        when(creditoService.generarCredito(1L))
                .thenReturn(credito);
        when(cronogramaPagoService.generarCronograma(10L))
                .thenReturn(cronograma);
        when(solicitudCreditoService.obtenerSolicitudPorId(1L))
                .thenReturn(solicitudAprobada);

        ProcesoAprobacionResponse response =
                facade.procesarCreditoCompleto(request);

        assertNotNull(response);
        assertEquals(1L, response.getIdSolicitud());
        assertEquals("APROBADA", response.getEstadoSolicitud());
        assertSame(evaluacionAprobada, response.getEvaluacion());
        assertSame(credito, response.getCredito());
        assertSame(cronograma, response.getCronograma());
        assertTrue(response.getMensaje().contains("aprobada"));

        InOrder orden = inOrder(
                solicitudCreditoService,
                evaluacionCreditoService,
                creditoService,
                cronogramaPagoService
        );

        orden.verify(solicitudCreditoService)
                .registrarSolicitud(request);
        orden.verify(evaluacionCreditoService)
                .evaluarSolicitud(1L);
        orden.verify(evaluacionCreditoService)
                .registrarResultadoEvaluacion(1L);
        orden.verify(creditoService)
                .generarCredito(1L);
        orden.verify(cronogramaPagoService)
                .generarCronograma(10L);
        orden.verify(solicitudCreditoService)
                .obtenerSolicitudPorId(1L);
    }

    @Test
    void procesarCreditoCompleto_rechazadoNoGeneraCredito() {
        SolicitudCreditoRequest request = crearRequest();
        SolicitudCreditoResponse solicitudPendiente =
                crearSolicitud(2L, "PENDIENTE");
        SolicitudCreditoResponse solicitudRechazada =
                crearSolicitud(2L, "RECHAZADA");

        EvaluacionResponse evaluacionRechazada =
                crearEvaluacion("RECHAZADO");

        when(solicitudCreditoService.registrarSolicitud(request))
                .thenReturn(solicitudPendiente);
        when(evaluacionCreditoService.registrarResultadoEvaluacion(2L))
                .thenReturn(evaluacionRechazada);
        when(solicitudCreditoService.obtenerSolicitudPorId(2L))
                .thenReturn(solicitudRechazada);

        ProcesoAprobacionResponse response =
                facade.procesarCreditoCompleto(request);

        assertNotNull(response);
        assertEquals(2L, response.getIdSolicitud());
        assertEquals("RECHAZADA", response.getEstadoSolicitud());
        assertSame(evaluacionRechazada, response.getEvaluacion());
        assertNull(response.getCredito());
        assertNull(response.getCronograma());
        assertTrue(response.getMensaje().contains("rechazada"));

        verify(evaluacionCreditoService).evaluarSolicitud(2L);
        verify(creditoService, never()).generarCredito(2L);
        verify(cronogramaPagoService, never()).generarCronograma(anyLong());
    }

    @Test
    void procesarCreditoCompleto_decisionInvalida() {
        SolicitudCreditoRequest request = crearRequest();
        SolicitudCreditoResponse solicitud =
                crearSolicitud(3L, "PENDIENTE");
        EvaluacionResponse evaluacionSinDecision =
                crearEvaluacion(null);

        when(solicitudCreditoService.registrarSolicitud(request))
                .thenReturn(solicitud);
        when(evaluacionCreditoService.registrarResultadoEvaluacion(3L))
                .thenReturn(evaluacionSinDecision);

        ReglaNegocioException exception = assertThrows(
                ReglaNegocioException.class,
                () -> facade.procesarCreditoCompleto(request)
        );

        assertEquals(
                "La evaluación no generó una decisión válida",
                exception.getMessage()
        );

        verify(creditoService, never()).generarCredito(3L);
    }

    @Test
    void procesarCreditoCompleto_propagaFalloDelCronograma() {
        SolicitudCreditoRequest request = crearRequest();
        SolicitudCreditoResponse solicitud =
                crearSolicitud(4L, "PENDIENTE");
        EvaluacionResponse evaluacionAprobada =
                crearEvaluacion("APROBADO");

        CreditoResponse credito = new CreditoResponse();
        credito.setIdCredito(40L);

        when(solicitudCreditoService.registrarSolicitud(request))
                .thenReturn(solicitud);
        when(evaluacionCreditoService.registrarResultadoEvaluacion(4L))
                .thenReturn(evaluacionAprobada);
        when(creditoService.generarCredito(4L))
                .thenReturn(credito);
        when(cronogramaPagoService.generarCronograma(40L))
                .thenThrow(new IllegalStateException(
                        "No se pudo generar el cronograma"
                ));

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> facade.procesarCreditoCompleto(request)
        );

        assertEquals(
                "No se pudo generar el cronograma",
                exception.getMessage()
        );

        verify(solicitudCreditoService, never())
                .obtenerSolicitudPorId(4L);
    }

    @Test
    void procesarCreditoCompleto_esTransaccional() throws Exception {
        Method metodo = ProcesoAprobacionFacade.class.getMethod(
                "procesarCreditoCompleto",
                SolicitudCreditoRequest.class
        );

        Transactional transactional =
                metodo.getAnnotation(Transactional.class);

        assertNotNull(transactional);
    }

    private SolicitudCreditoRequest crearRequest() {
        SolicitudCreditoRequest request =
                new SolicitudCreditoRequest();

        request.setIdCliente(1L);
        request.setIdTipoCredito(1L);
        request.setIdSede(1L);
        request.setMontoSolicitado(5000.0);
        request.setPlazoMeses(12);
        request.setMotivo("Capital de trabajo");

        return request;
    }

    private SolicitudCreditoResponse crearSolicitud(
            Long id,
            String estado) {

        SolicitudCreditoResponse response =
                new SolicitudCreditoResponse();

        response.setIdSolicitud(id);
        response.setEstadoSolicitud(estado);
        response.setMontoSolicitado(5000.0);
        response.setPlazoMeses(12);

        return response;
    }

    private EvaluacionResponse crearEvaluacion(String decision) {
        EvaluacionResponse response =
                new EvaluacionResponse();

        response.setIdEvaluacion(1L);
        response.setCapacidadPago(2000.0);
        response.setPuntajeRiesgo(80);
        response.setDecision(decision);

        return response;
    }
}