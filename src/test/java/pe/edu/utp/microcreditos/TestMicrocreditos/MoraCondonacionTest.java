package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.utp.microcreditos.config.ParametrosNegocio;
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

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Month;
import java.time.ZoneId;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MoraCondonacionTest {

    @Mock
    private MoraRepository moraRepository;

    @Mock
    private CuotaRepository cuotaRepository;

    @Mock
    private MoraFijaPorDiaStrategy estrategiaFija;

    @Mock
    private MoraPorcentajeSaldoStrategy estrategiaPorcentual;

    /*
     * Nueva dependencia requerida por MoraServiceImpl.
     */
    @Mock
    private ParametrosNegocio parametrosNegocio;

    private MoraServiceImpl moraService;
    private Cuota cuota;
    private Mora mora;

    @BeforeEach
    void setUp() {
        ZoneId zona = ZoneId.of("America/Lima");

        Clock clock = Clock.fixed(
                Instant.parse("2026-07-14T05:00:00Z"),
                zona
        );

        moraService = new MoraServiceImpl(
                moraRepository,
                cuotaRepository,
                estrategiaFija,
                estrategiaPorcentual,
                parametrosNegocio,
                clock
        );

        cuota = new Cuota();
        cuota.setIdCuota(1L);
        cuota.setNumeroCuota(1);
        cuota.setFechaVencimiento(
                LocalDate.of(
                        2026,
                        Month.JULY,
                        1
                )
        );
        cuota.setCapitalProgramado(1000.0);
        cuota.setInteresProgramado(100.0);
        cuota.setMoraGenerada(50.0);
        cuota.setMontoPagado(0.0);
        cuota.setEstadoCuota(
                EstadoCuota.VENCIDA
        );
        cuota.calcularSaldoPendiente();

        mora = new Mora();
        mora.setIdMora(10L);
        mora.setCuota(cuota);
        mora.setMontoMora(50.0);
        mora.setDiasAtraso(13);
        mora.setFechaCalculo(
                LocalDate.of(
                        2026,
                        Month.JULY,
                        14
                )
        );
        mora.setEstadoMora(
                EstadoMora.GENERADA
        );
    }

    @Test
    void condonarMora_restauraSaldoSinMora() {
        when(moraRepository.findById(10L))
                .thenReturn(Optional.of(mora));

        when(cuotaRepository.save(
                any(Cuota.class)
        )).thenAnswer(invocation ->
                invocation.getArgument(0)
        );

        when(moraRepository.save(
                any(Mora.class)
        )).thenAnswer(invocation ->
                invocation.getArgument(0)
        );

        MoraResponse response =
                moraService.condonarMora(10L);

        assertEquals(
                EstadoMora.CONDONADA,
                mora.getEstadoMora()
        );

        assertEquals(
                1100.0,
                cuota.getSaldoPendiente()
                        .doubleValue(),
                0.001
        );

        assertEquals(
                0.0,
                cuota.getMoraGenerada()
                        .doubleValue(),
                0.001
        );

        assertEquals(
                10L,
                response.getIdMora()
        );

        assertEquals(
                "CONDONADA",
                response.getEstadoMora()
        );

        verify(cuotaRepository)
                .save(cuota);

        verify(moraRepository)
                .save(mora);
    }

    @Test
    void condonarMora_rechazaSiYaTienePagos() {
        cuota.setMontoPagado(10.0);
        cuota.calcularSaldoPendiente();

        when(moraRepository.findById(10L))
                .thenReturn(Optional.of(mora));

        ReglaNegocioException exception =
                assertThrows(
                        ReglaNegocioException.class,
                        () -> moraService
                                .condonarMora(10L)
                );

        assertEquals(
                "No se puede condonar una mora después "
                        + "de registrar pagos en la cuota",
                exception.getMessage()
        );

        verify(
                cuotaRepository,
                never()
        ).save(any(Cuota.class));

        verify(
                moraRepository,
                never()
        ).save(any(Mora.class));
    }

    @Test
    void condonarMora_rechazaMoraCerrada() {
        mora.setEstadoMora(
                EstadoMora.PAGADA
        );

        when(moraRepository.findById(10L))
                .thenReturn(Optional.of(mora));

        ReglaNegocioException exception =
                assertThrows(
                        ReglaNegocioException.class,
                        () -> moraService
                                .condonarMora(10L)
                );

        assertEquals(
                "Solo se puede condonar una mora generada",
                exception.getMessage()
        );

        verify(
                cuotaRepository,
                never()
        ).save(any(Cuota.class));

        verify(
                moraRepository,
                never()
        ).save(any(Mora.class));
    }

    @Test
    void condonarMora_rechazaIdNulo() {
        ReglaNegocioException exception =
                assertThrows(
                        ReglaNegocioException.class,
                        () -> moraService
                                .condonarMora(null)
                );

        assertEquals(
                "El identificador de la mora es obligatorio",
                exception.getMessage()
        );

        verify(
                moraRepository,
                never()
        ).findById(any());
    }

    @Test
    void condonarMora_rechazaMoraSinCuota() {
        mora.setCuota(null);

        when(moraRepository.findById(10L))
                .thenReturn(Optional.of(mora));

        ReglaNegocioException exception =
                assertThrows(
                        ReglaNegocioException.class,
                        () -> moraService
                                .condonarMora(10L)
                );

        assertEquals(
                "La mora no está asociada a una cuota",
                exception.getMessage()
        );

        verify(
                cuotaRepository,
                never()
        ).save(any(Cuota.class));
    }
}