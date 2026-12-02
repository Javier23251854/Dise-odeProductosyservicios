package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.utp.microcreditos.exception.EstadoInvalidoException;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Credito;
import pe.edu.utp.microcreditos.model.CronogramaPago;
import pe.edu.utp.microcreditos.model.Cuota;
import pe.edu.utp.microcreditos.model.Reprogramacion;
import pe.edu.utp.microcreditos.model.SolicitudCredito;
import pe.edu.utp.microcreditos.model.enums.EstadoCredito;
import pe.edu.utp.microcreditos.model.enums.EstadoCronograma;
import pe.edu.utp.microcreditos.model.enums.EstadoCuota;
import pe.edu.utp.microcreditos.model.enums.EstadoReprogramacion;
import pe.edu.utp.microcreditos.record.ReprogramacionRequest;
import pe.edu.utp.microcreditos.record.ReprogramacionResponse;
import pe.edu.utp.microcreditos.repository.CreditoRepository;
import pe.edu.utp.microcreditos.repository.CronogramaPagoRepository;
import pe.edu.utp.microcreditos.repository.CuotaRepository;
import pe.edu.utp.microcreditos.repository.MoraRepository;
import pe.edu.utp.microcreditos.repository.ReprogramacionRepository;
import pe.edu.utp.microcreditos.service.impl.ReprogramacionServiceImpl;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReprogramacionServiceTest {

    @Mock
    private ReprogramacionRepository reprogramacionRepository;

    @Mock
    private CreditoRepository creditoRepository;

    @Mock
    private CronogramaPagoRepository cronogramaPagoRepository;

    @Mock
    private CuotaRepository cuotaRepository;

    @Mock
    private MoraRepository moraRepository;

    @InjectMocks
    private ReprogramacionServiceImpl reprogramacionService;

    private Credito credito;
    private Reprogramacion reprogramacion;
    private ReprogramacionRequest request;
    private CronogramaPago cronogramaVigente;
    private Cuota cuotaPendiente;
    private Cuota cuotaPagada;

    @BeforeEach
    void setUp() {
        credito = new Credito();
        credito.setIdCredito(1L);
        credito.setNumeroCredito("CRE-00001");
        credito.setEstadoCredito(EstadoCredito.DESEMBOLSADO);
        credito.setSaldoCapital(8000.0);
        credito.setMontoAprobado(10000.0);
        credito.setTasaInteres(12.0);
        credito.setPlazoMeses(12);
        credito.setSolicitudCredito(new SolicitudCredito());

        reprogramacion = new Reprogramacion();
        reprogramacion.setIdReprogramacion(1L);
        reprogramacion.setCredito(credito);
        reprogramacion.setMotivo("Dificultades financieras");
        reprogramacion.setNuevoPlazoMeses(18);
        reprogramacion.setEstadoReprogramacion(
                EstadoReprogramacion.PENDIENTE
        );
        reprogramacion.setFechaSolicitud(LocalDate.now());
        reprogramacion.setNuevaCuotaReferencial(444.44);

        request = new ReprogramacionRequest();
        request.setIdCredito(1L);
        request.setMotivo("Dificultades financieras");
        request.setNuevoPlazoMeses(18);

        cronogramaVigente = new CronogramaPago();
        cronogramaVigente.setIdCronograma(1L);
        cronogramaVigente.setCredito(credito);
        cronogramaVigente.setEstadoCronograma(
                EstadoCronograma.GENERADO
        );
        cronogramaVigente.setCuotas(new ArrayList<>());

        cuotaPendiente = crearCuota(
                1L,
                1,
                EstadoCuota.PENDIENTE,
                0.0
        );

        cuotaPagada = crearCuota(
                2L,
                2,
                EstadoCuota.PAGADA,
                760.0
        );

        cronogramaVigente.getCuotas().add(cuotaPendiente);
        cronogramaVigente.getCuotas().add(cuotaPagada);
    }

    @Test
    void solicitarReprogramacion_exito() {
        when(creditoRepository.findById(1L))
                .thenReturn(Optional.of(credito));

        when(reprogramacionRepository
                .existsByCreditoAndEstadoReprogramacion(
                        credito,
                        EstadoReprogramacion.PENDIENTE
                ))
                .thenReturn(false);

        when(reprogramacionRepository.save(any(Reprogramacion.class)))
                .thenAnswer(invocation -> {
                    Reprogramacion valor = invocation.getArgument(0);
                    valor.setIdReprogramacion(1L);
                    return valor;
                });

        ReprogramacionResponse response =
                reprogramacionService.solicitarReprogramacion(request);

        assertNotNull(response);
        assertEquals(1L, response.getIdReprogramacion());
        assertEquals("PENDIENTE", response.getEstadoReprogramacion());
        assertEquals(18, response.getNuevoPlazoMeses());
        assertNotNull(response.getNuevaCuotaReferencial());

        verify(reprogramacionRepository)
                .save(any(Reprogramacion.class));
    }

    @Test
    void solicitarReprogramacion_rechazaSolicitudPendienteDuplicada() {
        when(creditoRepository.findById(1L))
                .thenReturn(Optional.of(credito));

        when(reprogramacionRepository
                .existsByCreditoAndEstadoReprogramacion(
                        credito,
                        EstadoReprogramacion.PENDIENTE
                ))
                .thenReturn(true);

        assertThrows(
                ReglaNegocioException.class,
                () -> reprogramacionService
                        .solicitarReprogramacion(request)
        );

        verify(reprogramacionRepository, never())
                .save(any(Reprogramacion.class));
    }

    @Test
    void solicitarReprogramacion_creditoSinSaldo() {
        credito.setSaldoCapital(0.0);

        when(creditoRepository.findById(1L))
                .thenReturn(Optional.of(credito));

        assertThrows(
                ReglaNegocioException.class,
                () -> reprogramacionService
                        .solicitarReprogramacion(request)
        );

        verify(reprogramacionRepository, never())
                .save(any(Reprogramacion.class));
    }

    @Test
    void solicitarReprogramacion_creditoNoDesembolsado() {
        credito.setEstadoCredito(EstadoCredito.APROBADO);

        when(creditoRepository.findById(1L))
                .thenReturn(Optional.of(credito));

        assertThrows(
                ReglaNegocioException.class,
                () -> reprogramacionService
                        .solicitarReprogramacion(request)
        );
    }

    @Test
    void aprobarReprogramacion_creaNuevoCronogramaSinBorrarHistorial() {
        when(reprogramacionRepository.findById(1L))
                .thenReturn(Optional.of(reprogramacion));

        when(cronogramaPagoRepository
                .findFirstByCreditoAndEstadoCronogramaOrderByIdCronogramaDesc(
                        credito,
                        EstadoCronograma.GENERADO
                ))
                .thenReturn(Optional.of(cronogramaVigente));

        when(cuotaRepository.findByCronogramaPago(cronogramaVigente))
                .thenReturn(List.of(cuotaPendiente, cuotaPagada));

        when(cronogramaPagoRepository.save(any(CronogramaPago.class)))
                .thenAnswer(invocation -> {
                    CronogramaPago valor = invocation.getArgument(0);
                    if (valor.getIdCronograma() == null) {
                        valor.setIdCronograma(2L);
                    }
                    return valor;
                });

        when(creditoRepository.save(any(Credito.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        when(reprogramacionRepository.save(any(Reprogramacion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ReprogramacionResponse response =
                reprogramacionService.aprobarReprogramacion(1L);

        assertNotNull(response);
        assertEquals("APROBADA", response.getEstadoReprogramacion());
        assertEquals(18, credito.getPlazoMeses());
        assertEquals(
                EstadoCredito.REPROGRAMADO,
                credito.getEstadoCredito()
        );

        assertEquals(
                EstadoCronograma.REPROGRAMADO,
                cronogramaVigente.getEstadoCronograma()
        );
        assertEquals(
                EstadoCuota.REPROGRAMADA,
                cuotaPendiente.getEstadoCuota()
        );
        assertEquals(
                EstadoCuota.PAGADA,
                cuotaPagada.getEstadoCuota()
        );

        ArgumentCaptor<CronogramaPago> captor =
                ArgumentCaptor.forClass(CronogramaPago.class);

        verify(cronogramaPagoRepository, times(2))
                .save(captor.capture());

        CronogramaPago nuevoCronograma = captor.getAllValues()
                .stream()
                .filter(valor -> valor != cronogramaVigente)
                .findFirst()
                .orElseThrow();

        assertEquals(2L, nuevoCronograma.getIdCronograma());
        assertEquals(
                EstadoCronograma.GENERADO,
                nuevoCronograma.getEstadoCronograma()
        );
        assertSame(credito, nuevoCronograma.getCredito());
        assertEquals(18, nuevoCronograma.getNumeroCuotas());
        assertEquals(18, nuevoCronograma.getCuotas().size());
        assertEquals(
                8960.0,
                nuevoCronograma.getMontoTotalProgramado().doubleValue(),
                0.001
        );
        assertTrue(
                nuevoCronograma.getCuotas()
                        .stream()
                        .allMatch(cuota ->
                                cuota.getCronogramaPago()
                                        == nuevoCronograma
                        )
        );

        verify(cuotaRepository).saveAll(
                List.of(cuotaPendiente, cuotaPagada)
        );
        verify(cuotaRepository, never()).deleteAll(anyList());
        verify(creditoRepository).save(credito);
        verify(reprogramacionRepository).save(reprogramacion);
    }

    @Test
    void aprobarReprogramacion_sinCronogramaVigente() {
        when(reprogramacionRepository.findById(1L))
                .thenReturn(Optional.of(reprogramacion));

        when(cronogramaPagoRepository
                .findFirstByCreditoAndEstadoCronogramaOrderByIdCronogramaDesc(
                        credito,
                        EstadoCronograma.GENERADO
                ))
                .thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> reprogramacionService
                        .aprobarReprogramacion(1L)
        );

        verify(cronogramaPagoRepository, never())
                .save(any(CronogramaPago.class));
        verify(cuotaRepository, never()).deleteAll(anyList());
        verify(reprogramacionRepository, never())
                .save(any(Reprogramacion.class));
    }

    @Test
    void aprobarReprogramacion_noPendiente() {
        reprogramacion.setEstadoReprogramacion(
                EstadoReprogramacion.APROBADA
        );

        when(reprogramacionRepository.findById(1L))
                .thenReturn(Optional.of(reprogramacion));

        assertThrows(
                ReglaNegocioException.class,
                () -> reprogramacionService
                        .aprobarReprogramacion(1L)
        );

        verify(cronogramaPagoRepository, never())
                .save(any(CronogramaPago.class));
    }

    @Test
    void aprobarReprogramacion_plazoInvalido() {
        reprogramacion.setNuevoPlazoMeses(0);

        when(reprogramacionRepository.findById(1L))
                .thenReturn(Optional.of(reprogramacion));

        assertThrows(
                ReglaNegocioException.class,
                () -> reprogramacionService
                        .aprobarReprogramacion(1L)
        );
    }

    @Test
    void rechazarReprogramacion_exito() {
        when(reprogramacionRepository.findById(1L))
                .thenReturn(Optional.of(reprogramacion));

        when(reprogramacionRepository.save(any(Reprogramacion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ReprogramacionResponse response =
                reprogramacionService.rechazarReprogramacion(1L);

        assertEquals("RECHAZADA", response.getEstadoReprogramacion());
        verify(reprogramacionRepository).save(reprogramacion);
    }

    @Test
    void rechazarReprogramacion_noPendiente() {
        reprogramacion.setEstadoReprogramacion(
                EstadoReprogramacion.APROBADA
        );

        when(reprogramacionRepository.findById(1L))
                .thenReturn(Optional.of(reprogramacion));

        assertThrows(
                ReglaNegocioException.class,
                () -> reprogramacionService
                        .rechazarReprogramacion(1L)
        );

        verify(reprogramacionRepository, never())
                .save(any(Reprogramacion.class));
    }

    @Test
    void listarPorEstado_exito() {
        when(reprogramacionRepository.findByEstadoReprogramacion(
                EstadoReprogramacion.PENDIENTE
        )).thenReturn(List.of(reprogramacion));

        List<ReprogramacionResponse> responses =
                reprogramacionService.listarPorEstado("pendiente");

        assertEquals(1, responses.size());
        assertEquals(
                "PENDIENTE",
                responses.get(0).getEstadoReprogramacion()
        );
    }

    @Test
    void listarPorEstado_estadoInvalido() {
        assertThrows(
                EstadoInvalidoException.class,
                () -> reprogramacionService
                        .listarPorEstado("INEXISTENTE")
        );
    }


    @Test
    void obtenerPorId_exponeEstadoOperativo() {
        reprogramacion.setEstadoReprogramacion(
                EstadoReprogramacion.APROBADA
        );

        when(reprogramacionRepository.findById(1L))
                .thenReturn(
                        Optional.of(reprogramacion)
                );

        ReprogramacionResponse response =
                reprogramacionService
                        .obtenerPorId(1L);

        assertEquals(
                "APROBADA",
                response.getEstadoReprogramacion()
        );
        assertEquals(false, response.isPendiente());
        assertEquals(true, response.isAprobada());
        assertEquals(false, response.isRechazada());
        assertEquals(true, response.isProcesada());
    }

    private Cuota crearCuota(
            Long id,
            int numero,
            EstadoCuota estado,
            double montoPagado) {

        Cuota cuota = new Cuota();
        cuota.setIdCuota(id);
        cuota.setNumeroCuota(numero);
        cuota.setFechaVencimiento(
                LocalDate.now().plusMonths(numero)
        );
        cuota.setCapitalProgramado(666.67);
        cuota.setInteresProgramado(80.0);
        cuota.setMoraGenerada(13.33);
        cuota.setMontoPagado(montoPagado);
        cuota.setSaldoPendiente(
                Math.max(760.0 - montoPagado, 0.0)
        );
        cuota.setEstadoCuota(estado);
        cuota.setCronogramaPago(cronogramaVigente);
        return cuota;
    }
}
