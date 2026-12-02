package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.utp.microcreditos.config.ParametrosNegocio;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Analista;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.Empleo;
import pe.edu.utp.microcreditos.model.EvaluacionCredito;
import pe.edu.utp.microcreditos.model.HistorialCredito;
import pe.edu.utp.microcreditos.model.Ingreso;
import pe.edu.utp.microcreditos.model.ReglaEvaluacion;
import pe.edu.utp.microcreditos.model.ResultadoEvaluacion;
import pe.edu.utp.microcreditos.model.SolicitudCredito;
import pe.edu.utp.microcreditos.model.TipoCredito;
import pe.edu.utp.microcreditos.model.enums.CalificacionHistorial;
import pe.edu.utp.microcreditos.model.enums.EstadoRegla;
import pe.edu.utp.microcreditos.model.enums.EstadoSolicitud;
import pe.edu.utp.microcreditos.record.EvaluacionResponse;
import pe.edu.utp.microcreditos.repository.EmpleoRepository;
import pe.edu.utp.microcreditos.repository.EvaluacionCreditoRepository;
import pe.edu.utp.microcreditos.repository.HistorialCreditoRepository;
import pe.edu.utp.microcreditos.repository.IngresoRepository;
import pe.edu.utp.microcreditos.repository.ReglaEvaluacionRepository;
import pe.edu.utp.microcreditos.repository.ResultadoEvaluacionRepository;
import pe.edu.utp.microcreditos.repository.SolicitudCreditoRepository;
import pe.edu.utp.microcreditos.service.AnalistaService;
import pe.edu.utp.microcreditos.service.PerfilClienteService;
import pe.edu.utp.microcreditos.service.impl.EvaluacionCreditoServiceImpl;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Month;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EvaluacionCreditoServiceTest {

    @Mock
    private SolicitudCreditoRepository solicitudCreditoRepository;

    @Mock
    private EvaluacionCreditoRepository evaluacionCreditoRepository;

    @Mock
    private ResultadoEvaluacionRepository resultadoEvaluacionRepository;

    @Mock
    private AnalistaService analistaService;

    @Mock
    private ReglaEvaluacionRepository reglaEvaluacionRepository;

    @Mock
    private IngresoRepository ingresoRepository;

    @Mock
    private HistorialCreditoRepository historialCreditoRepository;

    @Mock
    private EmpleoRepository empleoRepository;

    @Mock
    private ParametrosNegocio parametrosNegocio;

    @Mock
    private PerfilClienteService perfilClienteService;

    @InjectMocks
    private EvaluacionCreditoServiceImpl service;

    private Cliente cliente;
    private TipoCredito tipoCredito;
    private SolicitudCredito solicitud;
    private Analista analista;
    private EvaluacionCredito evaluacion;
    private Ingreso ingreso;

    @BeforeEach
    void setUp() {
        cliente = new Cliente();
        cliente.setIdCliente(1L);
        cliente.setNombres("Juan");
        cliente.setApellidos("Perez");
        cliente.setFechaNacimiento(LocalDate.of(1995, Month.JANUARY, 1));

        tipoCredito = new TipoCredito();
        tipoCredito.setIdTipoCredito(1L);
        tipoCredito.setNombre("Consumo");
        tipoCredito.setTasaInteresBase(12.0);

        solicitud = new SolicitudCredito();
        solicitud.setIdSolicitud(1L);
        solicitud.setCliente(cliente);
        solicitud.setTipoCredito(tipoCredito);
        solicitud.setMontoSolicitado(1000.0);
        solicitud.setPlazoMeses(10);
        solicitud.cambiarEstado(EstadoSolicitud.PENDIENTE);

        analista = new Analista();
        analista.setIdAnalista(1L);
        analista.setNombres("Ana");
        analista.setApellidos("Lopez");

        ingreso = new Ingreso();
        ingreso.setMontoMensual(2000.0);

        evaluacion = new EvaluacionCredito();
        evaluacion.setIdEvaluacion(1L);
        evaluacion.setSolicitudCredito(solicitud);
        evaluacion.setIngresoValidado(2000.0);
        evaluacion.setCapacidadPago(1500.0);
        evaluacion.setPuntajeRiesgo(75);
        evaluacion.setObservacion("OK");
    }

    private Empleo crearEmpleoValido() {
        Empleo empleo = new Empleo();
        empleo.setEmpresa("Empresa SAC");
        empleo.setCargo("Asistente");
        empleo.setTipoContrato("PLANILLA");
        empleo.setAntiguedadMeses(12);
        empleo.setSueldoMensual(2500.0);
        empleo.setCliente(cliente);
        return empleo;
    }

    @Test
    void evaluarSolicitud_exito() {
        when(solicitudCreditoRepository.findById(1L)).thenReturn(Optional.of(solicitud));
        when(evaluacionCreditoRepository.findBySolicitudCredito(solicitud)).thenReturn(Optional.empty());
        when(analistaService.obtenerAnalistaActivoDisponible()).thenReturn(analista);
        when(ingresoRepository.findByCliente(cliente)).thenReturn(List.of(ingreso));
        when(evaluacionCreditoRepository.save(any(EvaluacionCredito.class))).thenAnswer(invocation -> {
            EvaluacionCredito evaluacionGuardada = invocation.getArgument(0);
            evaluacionGuardada.setIdEvaluacion(1L);
            return evaluacionGuardada;
        });
        when(resultadoEvaluacionRepository.findByEvaluacionCredito(any(EvaluacionCredito.class)))
                .thenReturn(Optional.empty());

        EvaluacionResponse response = service.evaluarSolicitud(1L);

        assertNotNull(response);
        assertEquals(1L, response.getIdEvaluacion());
        assertNotNull(response.getCapacidadPago());
        assertNotNull(response.getPuntajeRiesgo());
        assertEquals(EstadoSolicitud.PENDIENTE, solicitud.getEstadoSolicitud());
        verify(evaluacionCreditoRepository).save(any(EvaluacionCredito.class));
    }

    @Test
    void evaluarSolicitud_noEncontrada() {
        when(solicitudCreditoRepository.findById(1L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> service.evaluarSolicitud(1L));
    }

    @Test
    void evaluarSolicitud_noPendiente() {
        solicitud.cambiarEstado(EstadoSolicitud.APROBADA);
        when(solicitudCreditoRepository.findById(1L)).thenReturn(Optional.of(solicitud));

        assertThrows(ReglaNegocioException.class, () -> service.evaluarSolicitud(1L));
    }

    @Test
    void evaluarSolicitud_yaExiste() {
        when(solicitudCreditoRepository.findById(1L)).thenReturn(Optional.of(solicitud));
        when(evaluacionCreditoRepository.findBySolicitudCredito(solicitud)).thenReturn(Optional.of(evaluacion));

        assertThrows(ReglaNegocioException.class, () -> service.evaluarSolicitud(1L));
    }

    @Test
    void evaluarSolicitud_sinIngresos() {
        when(solicitudCreditoRepository.findById(1L)).thenReturn(Optional.of(solicitud));
        when(evaluacionCreditoRepository.findBySolicitudCredito(solicitud)).thenReturn(Optional.empty());
        when(analistaService.obtenerAnalistaActivoDisponible()).thenReturn(analista);
        when(ingresoRepository.findByCliente(cliente)).thenReturn(List.of());

        assertThrows(ReglaNegocioException.class, () -> service.evaluarSolicitud(1L));
    }

    @Test
    void registrarResultado_antiguedadInsuficiente() {
        when(solicitudCreditoRepository.findById(1L)).thenReturn(Optional.of(solicitud));
        when(evaluacionCreditoRepository.findBySolicitudCredito(solicitud)).thenReturn(Optional.of(evaluacion));
        when(resultadoEvaluacionRepository.findByEvaluacionCredito(evaluacion)).thenReturn(Optional.empty());
        when(empleoRepository.findByCliente(cliente)).thenReturn(List.of());
        when(resultadoEvaluacionRepository.save(any(ResultadoEvaluacion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        EvaluacionResponse response = service.registrarResultadoEvaluacion(1L);

        assertNotNull(response);
        assertEquals(EstadoSolicitud.RECHAZADA, solicitud.getEstadoSolicitud());
        assertEquals("RECHAZADO", response.getDecision());
        assertEquals(0.0, response.getMontoAprobado());
        assertEquals(0, response.getPlazoAprobadoMeses());
        verify(solicitudCreditoRepository).save(solicitud);
        verify(resultadoEvaluacionRepository).save(any(ResultadoEvaluacion.class));
    }

    @Test
    void registrarResultado_historialAltoRiesgo() {
        when(solicitudCreditoRepository.findById(1L)).thenReturn(Optional.of(solicitud));
        when(evaluacionCreditoRepository.findBySolicitudCredito(solicitud)).thenReturn(Optional.of(evaluacion));
        when(resultadoEvaluacionRepository.findByEvaluacionCredito(evaluacion)).thenReturn(Optional.empty());
        when(empleoRepository.findByCliente(cliente)).thenReturn(List.of(crearEmpleoValido()));

        HistorialCredito historial = new HistorialCredito();
        historial.setCalificacion(CalificacionHistorial.DEFICIENTE);
        when(historialCreditoRepository.findTopByClienteOrderByFechaConsultaDesc(cliente)).thenReturn(Optional.of(historial));
        when(resultadoEvaluacionRepository.save(any(ResultadoEvaluacion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        EvaluacionResponse response = service.registrarResultadoEvaluacion(1L);

        assertNotNull(response);
        assertEquals(EstadoSolicitud.RECHAZADA, solicitud.getEstadoSolicitud());
        assertEquals("RECHAZADO", response.getDecision());
        assertEquals(0.0, response.getMontoAprobado());
        assertEquals(0, response.getPlazoAprobadoMeses());
        verify(solicitudCreditoRepository).save(solicitud);
        verify(resultadoEvaluacionRepository).save(any(ResultadoEvaluacion.class));
    }

    @Test
    void registrarResultado_ratioAlto() {
        when(solicitudCreditoRepository.findById(1L)).thenReturn(Optional.of(solicitud));
        when(evaluacionCreditoRepository.findBySolicitudCredito(solicitud)).thenReturn(Optional.of(evaluacion));
        when(resultadoEvaluacionRepository.findByEvaluacionCredito(evaluacion)).thenReturn(Optional.empty());
        when(empleoRepository.findByCliente(cliente)).thenReturn(List.of(crearEmpleoValido()));
        when(historialCreditoRepository.findTopByClienteOrderByFechaConsultaDesc(cliente)).thenReturn(Optional.empty());
        when(parametrosNegocio.getRatioCuotaIngreso()).thenReturn(0.01);
        when(resultadoEvaluacionRepository.save(any(ResultadoEvaluacion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        EvaluacionResponse response = service.registrarResultadoEvaluacion(1L);

        assertNotNull(response);
        assertEquals(EstadoSolicitud.RECHAZADA, solicitud.getEstadoSolicitud());
        assertEquals("RECHAZADO", response.getDecision());
        assertEquals(0.0, response.getMontoAprobado());
        assertEquals(0, response.getPlazoAprobadoMeses());
        verify(solicitudCreditoRepository).save(solicitud);
        verify(resultadoEvaluacionRepository).save(any(ResultadoEvaluacion.class));
    }

    @Test
    void registrarResultado_fallbackSinReglaActiva() {
        when(solicitudCreditoRepository.findById(1L)).thenReturn(Optional.of(solicitud));
        when(evaluacionCreditoRepository.findBySolicitudCredito(solicitud)).thenReturn(Optional.of(evaluacion));
        when(resultadoEvaluacionRepository.findByEvaluacionCredito(evaluacion)).thenReturn(Optional.empty());
        when(empleoRepository.findByCliente(cliente)).thenReturn(List.of(crearEmpleoValido()));
        when(historialCreditoRepository.findTopByClienteOrderByFechaConsultaDesc(cliente)).thenReturn(Optional.empty());
        when(parametrosNegocio.getRatioCuotaIngreso()).thenReturn(0.4);
        when(reglaEvaluacionRepository.findByTipoCreditoAndEstadoRegla(tipoCredito, EstadoRegla.ACTIVA))
                .thenReturn(Optional.empty());
        when(resultadoEvaluacionRepository.save(any(ResultadoEvaluacion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        EvaluacionResponse response = service.registrarResultadoEvaluacion(1L);

        assertNotNull(response);
        assertNotNull(response.getDecision());
        assertEquals("APROBADO", response.getDecision());
        assertEquals(EstadoSolicitud.APROBADA, solicitud.getEstadoSolicitud());
        verify(resultadoEvaluacionRepository).save(any(ResultadoEvaluacion.class));
    }

    @Test
    void registrarResultado_conReglaActiva() {
        when(solicitudCreditoRepository.findById(1L)).thenReturn(Optional.of(solicitud));
        when(evaluacionCreditoRepository.findBySolicitudCredito(solicitud)).thenReturn(Optional.of(evaluacion));
        when(resultadoEvaluacionRepository.findByEvaluacionCredito(evaluacion)).thenReturn(Optional.empty());
        when(empleoRepository.findByCliente(cliente)).thenReturn(List.of(crearEmpleoValido()));
        when(historialCreditoRepository.findTopByClienteOrderByFechaConsultaDesc(cliente)).thenReturn(Optional.empty());
        when(parametrosNegocio.getRatioCuotaIngreso()).thenReturn(0.4);

        ReglaEvaluacion regla = mock(ReglaEvaluacion.class);
        when(reglaEvaluacionRepository.findByTipoCreditoAndEstadoRegla(tipoCredito, EstadoRegla.ACTIVA))
                .thenReturn(Optional.of(regla));
        when(regla.cumpleTodas(
                any(BigDecimal.class),
                anyInt(),
                any(BigDecimal.class),
                anyInt()
        )).thenReturn(true);
        when(regla.getNombreRegla()).thenReturn("Regla 1");
        when(resultadoEvaluacionRepository.save(any(ResultadoEvaluacion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        EvaluacionResponse response = service.registrarResultadoEvaluacion(1L);

        assertNotNull(response);
        assertNotNull(response.getDecision());
        assertEquals("APROBADO", response.getDecision());
        assertEquals(EstadoSolicitud.APROBADA, solicitud.getEstadoSolicitud());
        verify(resultadoEvaluacionRepository).save(any(ResultadoEvaluacion.class));
    }

    @Test
    void obtenerEvaluacion_noEncontrada() {
        when(solicitudCreditoRepository.findById(1L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> service.obtenerEvaluacionPorSolicitud(1L));
    }
}