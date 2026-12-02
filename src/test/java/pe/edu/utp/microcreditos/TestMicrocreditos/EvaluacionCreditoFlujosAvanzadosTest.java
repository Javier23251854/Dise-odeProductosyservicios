package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.utp.microcreditos.config.ParametrosNegocio;
import pe.edu.utp.microcreditos.config.TimeConfig;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EvaluacionCreditoFlujosAvanzadosTest {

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

    @BeforeEach
    void setUp() {
        cliente = new Cliente();
        cliente.setIdCliente(1L);
        cliente.setNombres("Juan");
        cliente.setApellidos("Pérez");
        cliente.setFechaNacimiento(
                LocalDate.of(1990, Month.JANUARY, 15)
        );

        tipoCredito = new TipoCredito();
        tipoCredito.setIdTipoCredito(1L);
        tipoCredito.setNombre("Capital de trabajo");
        tipoCredito.setTasaInteresBase(12.0);

        solicitud = new SolicitudCredito();
        solicitud.setIdSolicitud(1L);
        solicitud.setCliente(cliente);
        solicitud.setTipoCredito(tipoCredito);
        solicitud.setMontoSolicitado(new BigDecimal("1000.00"));
        solicitud.setPlazoMeses(10);
        solicitud.cambiarEstado(EstadoSolicitud.PENDIENTE);

        analista = new Analista();
        analista.setIdAnalista(1L);
        analista.setCodigoEmpleado("ANA-001");
        analista.setNombres("Ana");
        analista.setApellidos("López");

        evaluacion = new EvaluacionCredito();
        evaluacion.setIdEvaluacion(1L);
        evaluacion.setSolicitudCredito(solicitud);
        evaluacion.setAnalista(analista);
        evaluacion.setIngresoValidado(new BigDecimal("2000.00"));
        evaluacion.setEgresoEstimado(new BigDecimal("500.00"));
        evaluacion.setCapacidadPago(new BigDecimal("1500.00"));
        evaluacion.asignarPuntaje(75);
        evaluacion.setObservacion("Evaluación inicial");
    }

    @Test
    void evaluarSolicitud_sumaIngresosVigentesYAsignaPuntajeAlto() {
        prepararEvaluacionPendiente();

        Ingreso sueldo = ingreso("1200.00");
        Ingreso negocio = ingreso("800.00");
        Ingreso sinMonto = new Ingreso();

        when(ingresoRepository.findByCliente(cliente))
                .thenReturn(List.of(sueldo, negocio, sinMonto));
        when(evaluacionCreditoRepository.save(any(EvaluacionCredito.class)))
                .thenAnswer(invocation -> {
                    EvaluacionCredito guardada = invocation.getArgument(0);
                    guardada.setIdEvaluacion(50L);
                    return guardada;
                });
        when(resultadoEvaluacionRepository.findByEvaluacionCredito(
                any(EvaluacionCredito.class)
        )).thenReturn(Optional.empty());

        EvaluacionResponse response = service.evaluarSolicitud(1L);

        assertEquals(50L, response.getIdEvaluacion());
        assertEquals(1200.0, response.getCapacidadPago());
        assertEquals(90, response.getPuntajeRiesgo());

        ArgumentCaptor<EvaluacionCredito> captor =
                ArgumentCaptor.forClass(EvaluacionCredito.class);
        verify(evaluacionCreditoRepository).save(captor.capture());

        assertEquals(
                new BigDecimal("2000.00"),
                captor.getValue().getIngresoValidado()
        );
        assertTrue(
                captor.getValue().getObservacion().contains("Ana López")
        );
    }

    @Test
    void evaluarSolicitud_asignaPuntajeBueno() {
        EvaluacionResponse response = ejecutarEvaluacionConIngreso(
                "1500.00"
        );

        assertEquals(75, response.getPuntajeRiesgo());
        assertEquals(700.0, response.getCapacidadPago());
    }

    @Test
    void evaluarSolicitud_asignaPuntajeMinimo() {
        EvaluacionResponse response = ejecutarEvaluacionConIngreso(
                "1300.00"
        );

        assertEquals(60, response.getPuntajeRiesgo());
        assertEquals(500.0, response.getCapacidadPago());
    }

    @Test
    void evaluarSolicitud_asignaPuntajeBajo() {
        EvaluacionResponse response = ejecutarEvaluacionConIngreso(
                "1200.00"
        );

        assertEquals(40, response.getPuntajeRiesgo());
        assertEquals(400.0, response.getCapacidadPago());
    }

    @Test
    void obtenerEvaluacion_retornaResultadoPersistido() {
        ResultadoEvaluacion resultado = new ResultadoEvaluacion();
        resultado.setEvaluacionCredito(evaluacion);
        resultado.aprobar(
                new BigDecimal("900.00"),
                12.0,
                10,
                "Aprobación de prueba"
        );

        when(solicitudCreditoRepository.findById(1L))
                .thenReturn(Optional.of(solicitud));
        when(evaluacionCreditoRepository.findBySolicitudCredito(solicitud))
                .thenReturn(Optional.of(evaluacion));
        when(resultadoEvaluacionRepository.findByEvaluacionCredito(evaluacion))
                .thenReturn(Optional.of(resultado));

        EvaluacionResponse response =
                service.obtenerEvaluacionPorSolicitud(1L);

        assertEquals(1L, response.getIdEvaluacion());
        assertEquals("APROBADO", response.getDecision());
        assertEquals(900.0, response.getMontoAprobado());
        assertEquals("ANA-001", response.getCodigoAnalista());
    }

    @Test
    void obtenerEvaluacion_solicitudSinEvaluacionLanzaExcepcion() {
        when(solicitudCreditoRepository.findById(1L))
                .thenReturn(Optional.of(solicitud));
        when(evaluacionCreditoRepository.findBySolicitudCredito(solicitud))
                .thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> service.obtenerEvaluacionPorSolicitud(1L)
        );
    }

    @Test
    void registrarResultado_reglaUsaDeudaRealYAprueba() {
        HistorialCredito historial = historial(
                "300.00",
                "100.00",
                CalificacionHistorial.NORMAL
        );
        ReglaEvaluacion regla = reglaActiva("500.00", 50);

        prepararResultadoConHistorial(historial);
        when(reglaEvaluacionRepository.findByTipoCreditoAndEstadoRegla(
                tipoCredito,
                EstadoRegla.ACTIVA
        )).thenReturn(Optional.of(regla));
        when(resultadoEvaluacionRepository.save(any(ResultadoEvaluacion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        EvaluacionResponse response =
                service.registrarResultadoEvaluacion(1L);

        assertEquals("APROBADO", response.getDecision());
        assertEquals(EstadoSolicitud.APROBADA, solicitud.getEstadoSolicitud());
        assertEquals(55, evaluacion.getPuntajeRiesgo());
        verify(evaluacionCreditoRepository).save(evaluacion);
    }

    @Test
    void registrarResultado_reglaRechazaCuandoDeudaSuperaLimite() {
        HistorialCredito historial = historial(
                "600.00",
                "0.00",
                CalificacionHistorial.NORMAL
        );
        ReglaEvaluacion regla = reglaActiva("500.00", 60);

        prepararResultadoConHistorial(historial);
        when(reglaEvaluacionRepository.findByTipoCreditoAndEstadoRegla(
                tipoCredito,
                EstadoRegla.ACTIVA
        )).thenReturn(Optional.of(regla));
        when(resultadoEvaluacionRepository.save(any(ResultadoEvaluacion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        EvaluacionResponse response =
                service.registrarResultadoEvaluacion(1L);

        assertEquals("RECHAZADO", response.getDecision());
        assertEquals(EstadoSolicitud.RECHAZADA, solicitud.getEstadoSolicitud());
        assertEquals(0.0, response.getMontoAprobado());
    }

    @Test
    void registrarResultado_fallbackRespetaPuntajeConfigurado() {
        prepararResultadoSinHistorial();
        when(reglaEvaluacionRepository.findByTipoCreditoAndEstadoRegla(
                tipoCredito,
                EstadoRegla.ACTIVA
        )).thenReturn(Optional.empty());
        when(parametrosNegocio.getPuntajeMinimoAprobatorio())
                .thenReturn(80);
        when(resultadoEvaluacionRepository.save(any(ResultadoEvaluacion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        EvaluacionResponse response =
                service.registrarResultadoEvaluacion(1L);

        assertEquals("RECHAZADO", response.getDecision());
        assertEquals(EstadoSolicitud.RECHAZADA, solicitud.getEstadoSolicitud());
    }

    @Test
    void registrarResultado_fallbackUsaValorSeguroSiConfiguracionInvalida() {
        prepararResultadoSinHistorial();
        when(reglaEvaluacionRepository.findByTipoCreditoAndEstadoRegla(
                tipoCredito,
                EstadoRegla.ACTIVA
        )).thenReturn(Optional.empty());
        when(parametrosNegocio.getPuntajeMinimoAprobatorio())
                .thenReturn(0);
        when(resultadoEvaluacionRepository.save(any(ResultadoEvaluacion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        EvaluacionResponse response =
                service.registrarResultadoEvaluacion(1L);

        assertEquals("APROBADO", response.getDecision());
        assertEquals(EstadoSolicitud.APROBADA, solicitud.getEstadoSolicitud());
    }

    @Test
    void registrarResultado_plazoInvalidoNoPersisteResultado() {
        solicitud.setPlazoMeses(0);
        prepararHastaValidacionDeRatio();

        assertThrows(
                ReglaNegocioException.class,
                () -> service.registrarResultadoEvaluacion(1L)
        );

        verify(resultadoEvaluacionRepository, never())
                .save(any(ResultadoEvaluacion.class));
    }

    @Test
    void registrarResultado_ingresoValidadoInvalidoNoPersisteResultado() {
        evaluacion.setIngresoValidado(BigDecimal.ZERO);
        prepararHastaValidacionDeRatio();

        assertThrows(
                ReglaNegocioException.class,
                () -> service.registrarResultadoEvaluacion(1L)
        );

        verify(resultadoEvaluacionRepository, never())
                .save(any(ResultadoEvaluacion.class));
    }

    @Test
    void registrarResultado_ratioConfiguradoInvalidoNoPersisteResultado() {
        prepararHastaValidacionDeRatio();
        when(parametrosNegocio.getRatioCuotaIngreso()).thenReturn(0.0);

        assertThrows(
                ReglaNegocioException.class,
                () -> service.registrarResultadoEvaluacion(1L)
        );

        verify(resultadoEvaluacionRepository, never())
                .save(any(ResultadoEvaluacion.class));
    }

    @Test
    void registrarResultado_existenteNoVuelveAEvaluar() {
        ResultadoEvaluacion existente = new ResultadoEvaluacion();

        when(solicitudCreditoRepository.findById(1L))
                .thenReturn(Optional.of(solicitud));
        when(evaluacionCreditoRepository.findBySolicitudCredito(solicitud))
                .thenReturn(Optional.of(evaluacion));
        when(resultadoEvaluacionRepository.findByEvaluacionCredito(evaluacion))
                .thenReturn(Optional.of(existente));

        assertThrows(
                ReglaNegocioException.class,
                () -> service.registrarResultadoEvaluacion(1L)
        );

        verify(empleoRepository, never()).findByCliente(cliente);
    }

    private EvaluacionResponse ejecutarEvaluacionConIngreso(
            String montoIngreso) {

        prepararEvaluacionPendiente();
        when(ingresoRepository.findByCliente(cliente))
                .thenReturn(List.of(ingreso(montoIngreso)));
        when(evaluacionCreditoRepository.save(any(EvaluacionCredito.class)))
                .thenAnswer(invocation -> {
                    EvaluacionCredito guardada = invocation.getArgument(0);
                    guardada.setIdEvaluacion(1L);
                    return guardada;
                });
        when(resultadoEvaluacionRepository.findByEvaluacionCredito(
                any(EvaluacionCredito.class)
        )).thenReturn(Optional.empty());

        return service.evaluarSolicitud(1L);
    }

    private void prepararEvaluacionPendiente() {
        when(solicitudCreditoRepository.findById(1L))
                .thenReturn(Optional.of(solicitud));
        when(evaluacionCreditoRepository.findBySolicitudCredito(solicitud))
                .thenReturn(Optional.empty());
        when(analistaService.obtenerAnalistaActivoDisponible())
                .thenReturn(analista);
    }

    private void prepararResultadoConHistorial(
            HistorialCredito historial) {

        prepararHastaValidacionDeRatio();
        when(historialCreditoRepository
                .findTopByClienteOrderByFechaConsultaDesc(cliente))
                .thenReturn(Optional.of(historial));
        when(parametrosNegocio.getRatioCuotaIngreso()).thenReturn(0.40);
    }

    private void prepararResultadoSinHistorial() {
        prepararHastaValidacionDeRatio();
        when(historialCreditoRepository
                .findTopByClienteOrderByFechaConsultaDesc(cliente))
                .thenReturn(Optional.empty());
        when(parametrosNegocio.getRatioCuotaIngreso()).thenReturn(0.40);
    }

    private void prepararHastaValidacionDeRatio() {
        when(solicitudCreditoRepository.findById(1L))
                .thenReturn(Optional.of(solicitud));
        when(evaluacionCreditoRepository.findBySolicitudCredito(solicitud))
                .thenReturn(Optional.of(evaluacion));
        when(resultadoEvaluacionRepository.findByEvaluacionCredito(evaluacion))
                .thenReturn(Optional.empty());
        when(empleoRepository.findByCliente(cliente))
                .thenReturn(List.of(empleoValido()));
    }

    private Ingreso ingreso(String monto) {
        Ingreso ingreso = new Ingreso();
        ingreso.setMontoMensual(new BigDecimal(monto));
        return ingreso;
    }

    private Empleo empleoValido() {
        Empleo empleo = new Empleo();
        empleo.setAntiguedadMeses(24);
        empleo.setCliente(cliente);
        return empleo;
    }

    private HistorialCredito historial(
            String deudaVigente,
            String deudaAtrasada,
            CalificacionHistorial calificacion) {

        HistorialCredito historial = new HistorialCredito();
        historial.setCliente(cliente);
        historial.setDeudaVigente(new BigDecimal(deudaVigente));
        historial.setDeudaAtrasada(new BigDecimal(deudaAtrasada));
        historial.setCalificacion(calificacion);
        historial.setFechaConsulta(LocalDate.now(TimeConfig.ZONA_NEGOCIO));
        return historial;
    }

    private ReglaEvaluacion reglaActiva(
            String deudaMaxima,
            int puntajeMinimo) {

        ReglaEvaluacion regla = new ReglaEvaluacion();
        regla.setNombreRegla("Regla integral");
        regla.setEstadoRegla(EstadoRegla.ACTIVA);
        regla.setIngresoMinimo(new BigDecimal("1000.00"));
        regla.setPuntajeMinimo(puntajeMinimo);
        regla.setDeudaMaximaPermitida(new BigDecimal(deudaMaxima));
        regla.setEdadMinima(18);
        regla.setEdadMaxima(70);
        regla.setTipoCredito(tipoCredito);
        return regla;
    }
}
