package pe.edu.utp.microcreditos.TestMicrocreditos;

import java.time.Month;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.utp.microcreditos.config.ParametrosNegocio;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Cuota;
import pe.edu.utp.microcreditos.model.Mora;
import pe.edu.utp.microcreditos.model.enums.EstadoCuota;
import pe.edu.utp.microcreditos.model.enums.EstadoMora;
import pe.edu.utp.microcreditos.record.MoraResponse;
import pe.edu.utp.microcreditos.repository.CuotaRepository;
import pe.edu.utp.microcreditos.repository.MoraRepository;
import pe.edu.utp.microcreditos.service.impl.MoraServiceImpl;
import pe.edu.utp.microcreditos.patron.strategy.MoraFijaPorDiaStrategy;
import pe.edu.utp.microcreditos.patron.strategy.MoraPorcentajeSaldoStrategy;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MoraServiceTest {

    private static final LocalDate FECHA_PROCESO =
            LocalDate.of(2026, Month.JULY, 10);

    private static final ZoneId ZONA_HORARIA =
            ZoneId.of("America/Lima");

    @Mock
    private MoraRepository moraRepository;

    @Mock
    private CuotaRepository cuotaRepository;

    @Mock
    private MoraFijaPorDiaStrategy estrategiaFija;

    @Mock
    private MoraPorcentajeSaldoStrategy estrategiaPorcentual;

    @Mock
    private ParametrosNegocio parametrosNegocio;

    private MoraServiceImpl moraService;

    private Cuota cuotaPendienteVencida;
    private Cuota cuotaNoVencida;

    @BeforeEach
    void setUp() {
        Instant instanteFijo = FECHA_PROCESO
                .atStartOfDay(ZONA_HORARIA)
                .toInstant();

        Clock clock = Clock.fixed(
                instanteFijo,
                ZONA_HORARIA
        );

        moraService = new MoraServiceImpl(
                moraRepository,
                cuotaRepository,
                estrategiaFija,
                estrategiaPorcentual,
                parametrosNegocio,
                clock
        );

        cuotaPendienteVencida = crearCuota(
                1L,
                EstadoCuota.PENDIENTE,
                FECHA_PROCESO.minusDays(10),
                0.0,
                0.0
        );

        cuotaNoVencida = crearCuota(
                2L,
                EstadoCuota.PENDIENTE,
                FECHA_PROCESO.plusDays(5),
                0.0,
                0.0
        );
    }

    @Test
    void calcularMoraDeCuota_exitoConFechaDeterminista() {
        when(cuotaRepository.findById(1L))
                .thenReturn(Optional.of(cuotaPendienteVencida));

        when(moraRepository.findByCuota(cuotaPendienteVencida))
                .thenReturn(Optional.empty());

        when(estrategiaFija.calcular(bd("1100.00"), 10L))
                .thenReturn(bd("20.00"));

        when(cuotaRepository.save(any(Cuota.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        when(moraRepository.save(any(Mora.class)))
                .thenAnswer(invocation -> {
                    Mora mora = invocation.getArgument(0);
                    mora.setIdMora(1L);
                    return mora;
                });

        MoraResponse response =
                moraService.calcularMoraDeCuota(1L);

        assertNotNull(response);
        assertEquals(1L, response.getIdMora());
        assertEquals(1L, response.getIdCuota());
        assertEquals(10, response.getDiasAtraso());
        assertEquals(20.0, response.getMontoMora(), 0.001);
        assertEquals(1120.0, response.getSaldoPendienteCuota(), 0.001);
        assertEquals("VENCIDA", response.getEstadoCuota());
        assertEquals(FECHA_PROCESO, response.getFechaCalculo());

        verify(estrategiaFija).calcular(bd("1100.00"), 10L);
        verify(cuotaRepository).save(cuotaPendienteVencida);
        verify(moraRepository).save(any(Mora.class));
    }

    @Test
    void calcularMoraDeCuota_rechazaCuotaNoVencida() {
        when(cuotaRepository.findById(2L))
                .thenReturn(Optional.of(cuotaNoVencida));

        assertThrows(
                ReglaNegocioException.class,
                () -> moraService.calcularMoraDeCuota(2L)
        );

        verify(moraRepository, never()).save(any(Mora.class));
        verify(cuotaRepository, never()).save(any(Cuota.class));
    }

    @Test
    void calcularMoraDeCuota_rechazaCuotaNoEncontrada() {
        when(cuotaRepository.findById(99L))
                .thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> moraService.calcularMoraDeCuota(99L)
        );

        verify(moraRepository, never()).save(any(Mora.class));
    }

    @Test
    void actualizarMora_procesaPendienteVencidaYPagoParcial() {
        Cuota cuotaVencida = crearCuota(
                2L,
                EstadoCuota.VENCIDA,
                FECHA_PROCESO.minusDays(8),
                0.0,
                0.0
        );

        Cuota cuotaPagoParcial = crearCuota(
                3L,
                EstadoCuota.PAGO_PARCIAL,
                FECHA_PROCESO.minusDays(5),
                200.0,
                0.0
        );

        when(cuotaRepository
                .findByFechaVencimientoBeforeAndEstadoCuotaIn(
                        eq(FECHA_PROCESO),
                        anyList()
                ))
                .thenReturn(List.of(
                        cuotaPendienteVencida,
                        cuotaVencida,
                        cuotaPagoParcial
                ));

        when(moraRepository.findByCuota(any(Cuota.class)))
                .thenReturn(Optional.empty());

        when(estrategiaFija.calcular(any(BigDecimal.class), anyLong()))
                .thenReturn(bd("20.00"));

        when(cuotaRepository.save(any(Cuota.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        when(moraRepository.save(any(Mora.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        moraService.actualizarMoraDeCuotasVencidas();

        assertEquals(
                EstadoCuota.VENCIDA,
                cuotaPendienteVencida.getEstadoCuota()
        );

        assertEquals(
                EstadoCuota.VENCIDA,
                cuotaVencida.getEstadoCuota()
        );

        assertEquals(
                EstadoCuota.PAGO_PARCIAL,
                cuotaPagoParcial.getEstadoCuota()
        );

        assertEquals(1120.0, cuotaPendienteVencida.getSaldoPendiente().doubleValue(), 0.001);
        assertEquals(1120.0, cuotaVencida.getSaldoPendiente().doubleValue(), 0.001);
        assertEquals(920.0, cuotaPagoParcial.getSaldoPendiente().doubleValue(), 0.001);

        verify(cuotaRepository, times(3)).save(any(Cuota.class));
        verify(moraRepository, times(3)).save(any(Mora.class));
        verify(estrategiaFija, times(3))
                .calcular(any(BigDecimal.class), anyLong());
    }

    @Test
    void actualizarMora_consultaLosTresEstadosProcesables() {
        when(cuotaRepository
                .findByFechaVencimientoBeforeAndEstadoCuotaIn(
                        any(LocalDate.class),
                        anyList()
                ))
                .thenReturn(List.of());

        moraService.actualizarMoraDeCuotasVencidas();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<EstadoCuota>> estadosCaptor =
                ArgumentCaptor.forClass(List.class);

        verify(cuotaRepository)
                .findByFechaVencimientoBeforeAndEstadoCuotaIn(
                        eq(FECHA_PROCESO),
                        estadosCaptor.capture()
                );

        List<EstadoCuota> estados = estadosCaptor.getValue();

        assertEquals(3, estados.size());
        assertEquals(true, estados.contains(EstadoCuota.PENDIENTE));
        assertEquals(true, estados.contains(EstadoCuota.VENCIDA));
        assertEquals(true, estados.contains(EstadoCuota.PAGO_PARCIAL));
    }

    @Test
    void actualizarMora_sinCuotasNoGuardaNada() {
        when(cuotaRepository
                .findByFechaVencimientoBeforeAndEstadoCuotaIn(
                        eq(FECHA_PROCESO),
                        anyList()
                ))
                .thenReturn(List.of());

        moraService.actualizarMoraDeCuotasVencidas();

        verify(moraRepository, never()).save(any(Mora.class));
        verify(cuotaRepository, never()).save(any(Cuota.class));
    }

    @Test
    void calcularMora_conEstrategiaPorcentual() {
        when(parametrosNegocio
                .isUsarEstrategiaPorcentual())
                .thenReturn(true);

        when(cuotaRepository.findById(1L))
                .thenReturn(Optional.of(cuotaPendienteVencida));

        when(moraRepository.findByCuota(cuotaPendienteVencida))
                .thenReturn(Optional.empty());

        when(estrategiaPorcentual.calcular(bd("1100.00"), 10L))
                .thenReturn(bd("30.00"));

        when(cuotaRepository.save(any(Cuota.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        when(moraRepository.save(any(Mora.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        MoraResponse response =
                moraService.calcularMoraDeCuota(1L);

        assertEquals(30.0, response.getMontoMora(), 0.001);
        assertEquals(1130.0, response.getSaldoPendienteCuota(), 0.001);

        verify(estrategiaPorcentual).calcular(bd("1100.00"), 10L);
        verify(estrategiaFija, never())
                .calcular(any(BigDecimal.class), anyLong());
    }

    @Test
    void recalcularMoraPorcentual_noCalculaMoraSobreMoraAnterior() {
        when(parametrosNegocio
                .isUsarEstrategiaPorcentual())
                .thenReturn(true);

        cuotaPendienteVencida.setMoraGenerada(50.0);
        cuotaPendienteVencida.calcularSaldoPendiente();

        Mora moraExistente = crearMora(
                cuotaPendienteVencida,
                EstadoMora.GENERADA,
                50.0
        );

        when(cuotaRepository.findById(1L))
                .thenReturn(Optional.of(cuotaPendienteVencida));

        when(moraRepository.findByCuota(cuotaPendienteVencida))
                .thenReturn(Optional.of(moraExistente));

        when(estrategiaPorcentual.calcular(any(BigDecimal.class), eq(10L)))
                .thenReturn(bd("30.00"));

        when(cuotaRepository.save(any(Cuota.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        when(moraRepository.save(any(Mora.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        MoraResponse response =
                moraService.calcularMoraDeCuota(1L);

        ArgumentCaptor<BigDecimal> saldoCaptor =
                ArgumentCaptor.forClass(BigDecimal.class);

        verify(estrategiaPorcentual).calcular(
                saldoCaptor.capture(),
                eq(10L)
        );

        assertEquals(0, bd("1100.00").compareTo(saldoCaptor.getValue()));
        assertEquals(30.0, response.getMontoMora(), 0.001);
        assertEquals(1130.0, response.getSaldoPendienteCuota(), 0.001);
    }

    @Test
    void actualizarMora_noReabreMoraPagada() {
        Mora moraPagada = crearMora(
                cuotaPendienteVencida,
                EstadoMora.PAGADA,
                20.0
        );

        when(cuotaRepository
                .findByFechaVencimientoBeforeAndEstadoCuotaIn(
                        eq(FECHA_PROCESO),
                        anyList()
                ))
                .thenReturn(List.of(cuotaPendienteVencida));

        when(moraRepository.findByCuota(cuotaPendienteVencida))
                .thenReturn(Optional.of(moraPagada));

        moraService.actualizarMoraDeCuotasVencidas();

        verify(estrategiaFija, never())
                .calcular(any(BigDecimal.class), anyLong());
        verify(moraRepository, never()).save(any(Mora.class));
        verify(cuotaRepository, never()).save(any(Cuota.class));
    }

    @Test
    void calcularMoraDeCuota_noReabreMoraPagadaManualmente() {
        Mora moraPagada = crearMora(
                cuotaPendienteVencida,
                EstadoMora.PAGADA,
                20.0
        );

        when(cuotaRepository.findById(1L))
                .thenReturn(Optional.of(cuotaPendienteVencida));

        when(moraRepository.findByCuota(cuotaPendienteVencida))
                .thenReturn(Optional.of(moraPagada));

        assertThrows(
                ReglaNegocioException.class,
                () -> moraService.calcularMoraDeCuota(1L)
        );

        verify(estrategiaFija, never())
                .calcular(any(BigDecimal.class), anyLong());
        verify(moraRepository, never()).save(any(Mora.class));
    }

    private Cuota crearCuota(
            Long id,
            EstadoCuota estado,
            LocalDate fechaVencimiento,
            double montoPagado,
            double moraGenerada) {

        Cuota cuota = new Cuota();
        cuota.setIdCuota(id);
        cuota.setNumeroCuota(id.intValue());
        cuota.setFechaVencimiento(fechaVencimiento);
        cuota.setCapitalProgramado(1000.0);
        cuota.setInteresProgramado(100.0);
        cuota.setMoraGenerada(moraGenerada);
        cuota.setMontoPagado(montoPagado);
        cuota.setEstadoCuota(estado);
        cuota.calcularSaldoPendiente();

        return cuota;
    }

    private Mora crearMora(
            Cuota cuota,
            EstadoMora estado,
            double montoMora) {

        Mora mora = new Mora();
        mora.setIdMora(1L);
        mora.setCuota(cuota);
        mora.setDiasAtraso(10);
        mora.setMontoMora(montoMora);
        mora.setFechaCalculo(FECHA_PROCESO.minusDays(1));
        mora.setEstadoMora(estado);

        return mora;
    }
    private BigDecimal bd(String value) {
        return new BigDecimal(value);
    }

}
