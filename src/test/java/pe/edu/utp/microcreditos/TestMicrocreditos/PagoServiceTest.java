package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.utp.microcreditos.config.TimeConfig;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Credito;
import pe.edu.utp.microcreditos.model.CronogramaPago;
import pe.edu.utp.microcreditos.model.Cuota;
import pe.edu.utp.microcreditos.model.Mora;
import pe.edu.utp.microcreditos.model.Pago;
import pe.edu.utp.microcreditos.model.enums.EstadoCredito;
import pe.edu.utp.microcreditos.model.enums.EstadoCronograma;
import pe.edu.utp.microcreditos.model.enums.EstadoCuota;
import pe.edu.utp.microcreditos.model.enums.EstadoMora;
import pe.edu.utp.microcreditos.record.PagoRequest;
import pe.edu.utp.microcreditos.record.PagoResponse;
import pe.edu.utp.microcreditos.repository.CreditoRepository;
import pe.edu.utp.microcreditos.repository.CronogramaPagoRepository;
import pe.edu.utp.microcreditos.repository.CuotaRepository;
import pe.edu.utp.microcreditos.repository.MoraRepository;
import pe.edu.utp.microcreditos.repository.PagoRepository;
import pe.edu.utp.microcreditos.service.MoraService;
import pe.edu.utp.microcreditos.service.impl.PagoServiceImpl;

import java.time.LocalDate;
import java.time.Month;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PagoServiceTest {

    @Mock
    private PagoRepository pagoRepository;

    @Mock
    private CuotaRepository cuotaRepository;

    @Mock
    private CreditoRepository creditoRepository;

    @Mock
    private CronogramaPagoRepository cronogramaPagoRepository;

    @Mock
    private MoraRepository moraRepository;

    @Mock
    private MoraService moraService;

    @InjectMocks
    private PagoServiceImpl pagoService;

    private static final LocalDate FECHA_BASE =
            LocalDate.now(TimeConfig.ZONA_NEGOCIO);

    private Cuota cuota;
    private Credito credito;
    private CronogramaPago cronograma;
    private PagoRequest request;
    private Mora mora;

    @BeforeEach
    void setUp() {
        credito = new Credito();
        credito.setIdCredito(1L);
        credito.setEstadoCredito(EstadoCredito.DESEMBOLSADO);
        credito.setSaldoCapital(1000.0);
        credito.setNumeroCredito("CRE-00001");

        cronograma = new CronogramaPago();
        cronograma.setIdCronograma(1L);
        cronograma.setCredito(credito);
        cronograma.setCuotas(new ArrayList<>());

        cuota = new Cuota();
        cuota.setIdCuota(1L);
        cuota.setNumeroCuota(1);
        cuota.setCronogramaPago(cronograma);
        cuota.setCapitalProgramado(1000.0);
        cuota.setInteresProgramado(100.0);
        cuota.setMoraGenerada(0.0);
        cuota.setMontoPagado(0.0);
        cuota.setEstadoCuota(EstadoCuota.PENDIENTE);
        cuota.setFechaVencimiento(FECHA_BASE.plusDays(5));
        cuota.inicializar();

        cronograma.getCuotas().add(cuota);

        mora = new Mora();
        mora.setIdMora(1L);
        mora.setCuota(cuota);
        mora.setEstadoMora(EstadoMora.GENERADA);
        mora.setMontoMora(50.0);
        mora.setFechaCalculo(FECHA_BASE);

        request = new PagoRequest();
        request.setIdCuota(1L);
        request.setMedioPago("EFECTIVO");
        request.setNumeroOperacion("PAG-001");
        request.setObservacion("Pago de cuota 1");
    }

    @Test
    void registrarPago_exito() {
        request.setMontoPagado(500.0);

        when(cuotaRepository.findById(1L)).thenReturn(Optional.of(cuota));
        when(moraRepository.findByCuota(cuota)).thenReturn(Optional.empty());
        when(cuotaRepository.save(any(Cuota.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(creditoRepository.save(any(Credito.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(cronogramaPagoRepository.save(any(CronogramaPago.class))).thenReturn(cronograma);
        when(pagoRepository.save(any(Pago.class))).thenAnswer(invocation -> {
            Pago pago = invocation.getArgument(0);
            pago.setIdPago(1L);
            return pago;
        });

        PagoResponse response = pagoService.registrarPago(request);

        assertNotNull(response);
        assertEquals(1L, response.getIdPago());
        assertEquals(1L, response.getIdCuota());
        assertEquals(500.0, response.getMontoPagado());
        assertEquals("PAGO_PARCIAL", response.getEstadoCuota());
        assertEquals(1L, response.getIdCredito());
        assertEquals("CRE-00001", response.getNumeroCredito());
        assertEquals(600.0, response.getSaldoCapitalCredito());
        assertEquals(0.0, response.getMontoAplicadoMora());
        assertEquals(100.0, response.getMontoAplicadoInteres());
        assertEquals(400.0, response.getMontoAplicadoCapital());
        assertEquals(600.0, response.getSaldoPendienteCuota());

        verify(cuotaRepository).save(any(Cuota.class));
        verify(creditoRepository).save(any(Credito.class));
        verify(cronogramaPagoRepository).save(any(CronogramaPago.class));
        verify(pagoRepository).save(any(Pago.class));
        verify(moraRepository, never()).save(any(Mora.class));
    }

    @Test
    void registrarPago_pagoCompletoYMarcarCuotaPagada() {
        request.setMontoPagado(1100.0);

        when(cuotaRepository.findById(1L)).thenReturn(Optional.of(cuota));
        when(moraRepository.findByCuota(cuota)).thenReturn(Optional.empty());
        when(cuotaRepository.save(any(Cuota.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(creditoRepository.save(any(Credito.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(cronogramaPagoRepository.save(any(CronogramaPago.class))).thenReturn(cronograma);
        when(pagoRepository.save(any(Pago.class))).thenAnswer(invocation -> {
            Pago pago = invocation.getArgument(0);
            pago.setIdPago(2L);
            return pago;
        });

        PagoResponse response = pagoService.registrarPago(request);

        assertNotNull(response);
        assertEquals(2L, response.getIdPago());
        assertEquals(1100.0, response.getMontoPagado());
        assertEquals("PAGADA", response.getEstadoCuota());
        assertEquals(0.0, response.getSaldoCapitalCredito());
    }

    @Test
    void registrarPago_conMora() {
        request.setMontoPagado(1150.0);

        when(cuotaRepository.findById(1L)).thenReturn(Optional.of(cuota));
        when(moraRepository.findByCuota(cuota)).thenReturn(Optional.of(mora));
        when(cuotaRepository.save(any(Cuota.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(creditoRepository.save(any(Credito.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(cronogramaPagoRepository.save(any(CronogramaPago.class))).thenReturn(cronograma);
        when(moraRepository.save(any(Mora.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(pagoRepository.save(any(Pago.class))).thenAnswer(invocation -> {
            Pago pago = invocation.getArgument(0);
            pago.setIdPago(3L);
            return pago;
        });

        PagoResponse response = pagoService.registrarPago(request);

        assertNotNull(response);
        assertEquals(3L, response.getIdPago());
        assertEquals(1150.0, response.getMontoPagado());
        assertEquals(1150.0, cuota.getMontoPagado().doubleValue());
        assertEquals(0.0, cuota.getSaldoPendiente().doubleValue());
        assertEquals(EstadoMora.PAGADA, mora.getEstadoMora());
        assertEquals("PAGADA", response.getEstadoCuota());
        assertEquals(0.0, response.getSaldoCapitalCredito());
        assertEquals(50.0, response.getMontoAplicadoMora());
        assertEquals(100.0, response.getMontoAplicadoInteres());
        assertEquals(1000.0, response.getMontoAplicadoCapital());
        assertEquals(0.0, response.getSaldoPendienteCuota());

        verify(moraRepository).save(any(Mora.class));
    }

    @Test
    void registrarPago_pagoExactoDeMora() {
        request.setMontoPagado(50.0);

        when(cuotaRepository.findById(1L)).thenReturn(Optional.of(cuota));
        when(moraRepository.findByCuota(cuota)).thenReturn(Optional.of(mora));
        when(cuotaRepository.save(any(Cuota.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(creditoRepository.save(any(Credito.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(cronogramaPagoRepository.save(any(CronogramaPago.class)))
                .thenReturn(cronograma);
        when(moraRepository.save(any(Mora.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(pagoRepository.save(any(Pago.class)))
                .thenAnswer(invocation -> {
                    Pago pago = invocation.getArgument(0);
                    pago.setIdPago(4L);
                    return pago;
                });

        PagoResponse response = pagoService.registrarPago(request);

        assertNotNull(response);
        assertEquals(4L, response.getIdPago());
        assertEquals(50.0, response.getMontoPagado());
        assertEquals(50.0, cuota.getMontoPagado().doubleValue());
        assertEquals(1100.0, cuota.getSaldoPendiente().doubleValue());
        assertEquals("PAGO_PARCIAL", response.getEstadoCuota());
        assertEquals(1000.0, response.getSaldoCapitalCredito());
        assertEquals(EstadoMora.PAGADA, mora.getEstadoMora());
        assertEquals(50.0, response.getMontoAplicadoMora());
        assertEquals(0.0, response.getMontoAplicadoInteres());
        assertEquals(0.0, response.getMontoAplicadoCapital());

        verify(moraRepository).save(mora);
        verify(pagoRepository).save(any(Pago.class));
    }

    @Test
    void registrarPago_montoExcedeSaldoConMora() {
        request.setMontoPagado(1200.0);

        when(cuotaRepository.findById(1L)).thenReturn(Optional.of(cuota));
        when(moraRepository.findByCuota(cuota)).thenReturn(Optional.of(mora));

        ReglaNegocioException exception = assertThrows(
                ReglaNegocioException.class,
                () -> pagoService.registrarPago(request)
        );

        assertTrue(exception.getMessage().contains("no puede exceder"));
        assertEquals(EstadoMora.GENERADA, mora.getEstadoMora());

        verify(pagoRepository, never()).save(any(Pago.class));
        verify(moraRepository, never()).save(any(Mora.class));
        verify(cuotaRepository, never()).save(any(Cuota.class));
    }

    @Test
    void registrarPago_montoInsuficienteConMora() {
        mora.setMontoMora(100.0);
        request.setMontoPagado(50.0);

        when(cuotaRepository.findById(1L)).thenReturn(Optional.of(cuota));
        when(moraRepository.findByCuota(cuota)).thenReturn(Optional.of(mora));

        ReglaNegocioException exception = assertThrows(
                ReglaNegocioException.class,
                () -> pagoService.registrarPago(request)
        );

        assertTrue(exception.getMessage().contains("no cubre la mora"));
        verify(pagoRepository, never()).save(any(Pago.class));
        verify(moraRepository, never()).save(any(Mora.class));
    }

    @Test
    void registrarPago_cuotaNoEncontrada() {
        request.setMontoPagado(500.0);

        when(cuotaRepository.findById(1L)).thenReturn(Optional.empty());

        RecursoNoEncontradoException exception = assertThrows(
                RecursoNoEncontradoException.class,
                () -> pagoService.registrarPago(request)
        );

        assertTrue(exception.getMessage().contains("Cuota"));
        verify(pagoRepository, never()).save(any(Pago.class));
    }

    @Test
    void registrarPago_cuotaSinCronograma() {
        request.setMontoPagado(500.0);
        cuota.setCronogramaPago(null);

        when(cuotaRepository.findById(1L)).thenReturn(Optional.of(cuota));

        ReglaNegocioException exception = assertThrows(
                ReglaNegocioException.class,
                () -> pagoService.registrarPago(request)
        );

        assertTrue(exception.getMessage().contains("no está asociada correctamente"));
        verify(pagoRepository, never()).save(any(Pago.class));
    }

    @Test
    void registrarPago_cuotaSinCreditoEnCronograma() {
        request.setMontoPagado(500.0);
        cronograma.setCredito(null);

        when(cuotaRepository.findById(1L)).thenReturn(Optional.of(cuota));

        ReglaNegocioException exception = assertThrows(
                ReglaNegocioException.class,
                () -> pagoService.registrarPago(request)
        );

        assertTrue(exception.getMessage().contains("no está asociada correctamente"));
        verify(pagoRepository, never()).save(any(Pago.class));
    }

    @Test
    void registrarPago_creditoCancelado() {
        request.setMontoPagado(500.0);
        credito.setEstadoCredito(EstadoCredito.CANCELADO);

        when(cuotaRepository.findById(1L)).thenReturn(Optional.of(cuota));

        ReglaNegocioException exception = assertThrows(
                ReglaNegocioException.class,
                () -> pagoService.registrarPago(request)
        );

        assertTrue(exception.getMessage().contains("crédito cancelado"));
        verify(pagoRepository, never()).save(any(Pago.class));
    }

    @Test
    void registrarPago_creditoNoDesembolsadoNiReprogramado() {
        request.setMontoPagado(500.0);
        credito.setEstadoCredito(EstadoCredito.APROBADO);

        when(cuotaRepository.findById(1L)).thenReturn(Optional.of(cuota));

        ReglaNegocioException exception = assertThrows(
                ReglaNegocioException.class,
                () -> pagoService.registrarPago(request)
        );

        assertTrue(exception.getMessage().contains("desembolsados o reprogramados"));
        verify(pagoRepository, never()).save(any(Pago.class));
    }

    @Test
    void registrarPago_creditoReprogramado_exito() {
        request.setMontoPagado(500.0);
        credito.setEstadoCredito(EstadoCredito.REPROGRAMADO);

        when(cuotaRepository.findById(1L)).thenReturn(Optional.of(cuota));
        when(moraRepository.findByCuota(cuota)).thenReturn(Optional.empty());
        when(cuotaRepository.save(any(Cuota.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(creditoRepository.save(any(Credito.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(cronogramaPagoRepository.save(any(CronogramaPago.class))).thenReturn(cronograma);
        when(pagoRepository.save(any(Pago.class))).thenAnswer(invocation -> {
            Pago pago = invocation.getArgument(0);
            pago.setIdPago(5L);
            return pago;
        });

        PagoResponse response = pagoService.registrarPago(request);

        assertNotNull(response);
        assertEquals(5L, response.getIdPago());
        assertEquals("REPROGRAMADO", response.getEstadoCredito());
        assertEquals(500.0, response.getMontoPagado());
    }

    @Test
    void listarPagosPorCuota_exito() {
        Pago pago1 = new Pago();
        pago1.setIdPago(1L);
        pago1.setCuota(cuota);
        pago1.setMontoPagado(500.0);
        pago1.setFechaPago(FECHA_BASE);
        pago1.setMedioPago("EFECTIVO");
        pago1.setNumeroOperacion("PAG-001");

        Pago pago2 = new Pago();
        pago2.setIdPago(2L);
        pago2.setCuota(cuota);
        pago2.setMontoPagado(600.0);
        pago2.setFechaPago(FECHA_BASE);
        pago2.setMedioPago("TRANSFERENCIA");
        pago2.setNumeroOperacion("PAG-002");

        when(cuotaRepository.findById(1L)).thenReturn(Optional.of(cuota));
        when(pagoRepository.findByCuota(cuota)).thenReturn(List.of(pago1, pago2));

        List<PagoResponse> responses = pagoService.listarPagosPorCuota(1L);

        assertNotNull(responses);
        assertEquals(2, responses.size());
        assertEquals(500.0, responses.get(0).getMontoPagado());
        assertEquals(600.0, responses.get(1).getMontoPagado());
        assertEquals("CRE-00001", responses.get(0).getNumeroCredito());
    }

    @Test
    void listarPagosPorCuota_cuotaNoEncontrada() {
        when(cuotaRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> pagoService.listarPagosPorCuota(99L));
        verify(pagoRepository, never()).findByCuota(any(Cuota.class));
    }

    @Test
    void listarPagosPorRangoFechas_exito() {
        LocalDate fechaInicio = LocalDate.of(2026, Month.JULY, 1);
        LocalDate fechaFin = LocalDate.of(2026, Month.JULY, 31);

        Pago pago1 = new Pago();
        pago1.setIdPago(10L);
        pago1.setCuota(cuota);
        pago1.setMontoPagado(300.0);
        pago1.setFechaPago(LocalDate.of(2026, Month.JULY, 1));
        pago1.setMedioPago("EFECTIVO");
        pago1.setNumeroOperacion("PAG-010");

        Pago pago2 = new Pago();
        pago2.setIdPago(11L);
        pago2.setCuota(cuota);
        pago2.setMontoPagado(700.0);
        pago2.setFechaPago(LocalDate.of(2026, Month.JULY, 5));
        pago2.setMedioPago("YAPE");
        pago2.setNumeroOperacion("PAG-011");

        when(pagoRepository.findByFechaPagoBetween(fechaInicio, fechaFin))
                .thenReturn(List.of(pago1, pago2));

        List<PagoResponse> responses = pagoService.listarPagosPorRangoFechas(fechaInicio, fechaFin);

        assertNotNull(responses);
        assertEquals(2, responses.size());
        assertEquals(10L, responses.get(0).getIdPago());
        assertEquals(11L, responses.get(1).getIdPago());
        assertEquals("CRE-00001", responses.get(0).getNumeroCredito());
    }

    @Test
    void listarPagosPorRangoFechas_rangoInvalidoPorNullInicio() {
        LocalDate fechaFin = LocalDate.of(2026, Month.JULY, 31);

        assertThrows(
                ReglaNegocioException.class,
                () -> pagoService.listarPagosPorRangoFechas(null, fechaFin)
        );
    }

    @Test
    void listarPagosPorRangoFechas_rangoInvalidoPorNullFin() {
        LocalDate fechaInicio = LocalDate.of(2026, Month.JULY, 1);

        assertThrows(
                ReglaNegocioException.class,
                () -> pagoService.listarPagosPorRangoFechas(fechaInicio, null)
        );
    }

    @Test
    void listarPagosPorRangoFechas_rangoInvalidoPorFinAntesDeInicio() {
        LocalDate fechaInicio = LocalDate.of(2026, Month.JULY, 31);
        LocalDate fechaFin = LocalDate.of(2026, Month.JULY, 1);

        assertThrows(
                ReglaNegocioException.class,
                () -> pagoService.listarPagosPorRangoFechas(fechaInicio, fechaFin)
        );
    }

    @Test
    void registrarPago_numeroOperacionDuplicado() {
        request.setMontoPagado(100.0);

        when(pagoRepository.existsByNumeroOperacion("PAG-001"))
                .thenReturn(true);

        assertThrows(
                ReglaNegocioException.class,
                () -> pagoService.registrarPago(request)
        );

        verifyNoInteractions(cuotaRepository);
    }

    @Test
    void registrarPago_generaMoraAutomaticamenteSiEstaVencida() {
        request.setMontoPagado(1150.0);
        cuota.setFechaVencimiento(FECHA_BASE.minusDays(5));

        when(cuotaRepository.findById(1L))
                .thenReturn(Optional.of(cuota));

        when(moraRepository.findByCuota(cuota))
                .thenReturn(
                        Optional.empty(),
                        Optional.of(mora)
                );

        when(moraService.calcularMoraDeCuota(1L))
                .thenAnswer(invocation -> {
                    cuota.setMoraGenerada(50.0);
                    cuota.calcularSaldoPendiente();

                    pe.edu.utp.microcreditos.record.MoraResponse response =
                            new pe.edu.utp.microcreditos.record.MoraResponse();

                    response.setIdMora(1L);
                    response.setIdCuota(1L);
                    response.setMontoMora(50.0);
                    return response;
                });

        when(cuotaRepository.save(any(Cuota.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        when(creditoRepository.save(any(Credito.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        when(cronogramaPagoRepository.save(any(CronogramaPago.class)))
                .thenReturn(cronograma);

        when(moraRepository.save(any(Mora.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        when(pagoRepository.save(any(Pago.class)))
                .thenAnswer(invocation -> {
                    Pago pago = invocation.getArgument(0);
                    pago.setIdPago(20L);
                    return pago;
                });

        PagoResponse response =
                pagoService.registrarPago(request);

        assertEquals(20L, response.getIdPago());
        assertEquals("PAGADA", response.getEstadoCuota());
        assertEquals(
                EstadoMora.PAGADA,
                mora.getEstadoMora()
        );

        verify(moraService).calcularMoraDeCuota(1L);
    }

    @Test
    void registrarPago_requestNulo() {
        assertThrows(
                ReglaNegocioException.class,
                () -> pagoService.registrarPago(null)
        );
    }

    @Test
    void registrarPago_cuotaYaPagada() {
        request.setMontoPagado(10.0);
        cuota.setMontoPagado(1100.0);
        cuota.calcularSaldoPendiente();
        cuota.setEstadoCuota(EstadoCuota.PAGADA);

        when(cuotaRepository.findById(1L))
                .thenReturn(Optional.of(cuota));

        when(moraRepository.findByCuota(cuota))
                .thenReturn(Optional.empty());

        assertThrows(
                ReglaNegocioException.class,
                () -> pagoService.registrarPago(request)
        );

        verify(pagoRepository, never())
                .save(any(Pago.class));
    }

    @Test
    void registrarPago_moraConMontoInvalido() {
        request.setMontoPagado(100.0);
        mora.setMontoMora(0.0);

        when(cuotaRepository.findById(1L))
                .thenReturn(Optional.of(cuota));

        when(moraRepository.findByCuota(cuota))
                .thenReturn(Optional.of(mora));

        assertThrows(
                ReglaNegocioException.class,
                () -> pagoService.registrarPago(request)
        );
    }


    @Test
    void registrarPago_rechazaCronogramaHistoricoReprogramado() {
        request.setMontoPagado(500.0);
        cronograma.setEstadoCronograma(
                EstadoCronograma.REPROGRAMADO
        );

        when(cuotaRepository.findById(1L))
                .thenReturn(Optional.of(cuota));

        ReglaNegocioException exception =
                assertThrows(
                        ReglaNegocioException.class,
                        () -> pagoService
                                .registrarPago(request)
                );

        assertTrue(
                exception.getMessage()
                        .contains(
                                "cronograma reprogramado"
                        )
        );

        verify(pagoRepository, never())
                .save(any(Pago.class));
        verifyNoInteractions(moraRepository);
    }

}
