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
import pe.edu.utp.microcreditos.model.enums.EstadoCronograma;
import pe.edu.utp.microcreditos.model.enums.EstadoCuota;
import pe.edu.utp.microcreditos.record.CronogramaResponse;
import pe.edu.utp.microcreditos.record.CuotaResponse;
import pe.edu.utp.microcreditos.repository.CreditoRepository;
import pe.edu.utp.microcreditos.repository.CronogramaPagoRepository;
import pe.edu.utp.microcreditos.repository.CuotaRepository;
import pe.edu.utp.microcreditos.service.impl.CronogramaPagoServiceImpl;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CronogramaPagoServiceTest {

    @Mock
    private CreditoRepository creditoRepository;

    @Mock
    private CronogramaPagoRepository
            cronogramaPagoRepository;

    @Mock
    private CuotaRepository cuotaRepository;

    @InjectMocks
    private CronogramaPagoServiceImpl
            cronogramaPagoService;

    private Credito credito;

    @BeforeEach
    void setUp() {
        credito = new Credito();
        credito.setIdCredito(1L);
        credito.setMontoAprobado(10000.0);
        credito.setSaldoCapital(10000.0);
        credito.setTasaInteres(12.0);
        credito.setPlazoMeses(12);
    }

    @Test
    void generarCronograma_incluyeInteresYGeneraCuotas() {
        prepararGeneracion();

        CronogramaResponse response =
                cronogramaPagoService
                        .generarCronograma(1L);

        assertEquals(
                11200.0,
                response.getMontoTotalProgramado(),
                0.001
        );
        assertEquals(
                "GENERADO",
                response.getEstadoCronograma()
        );

        verify(cronogramaPagoRepository)
                .save(argThat(cronograma ->
                        cronograma.estaVigente()
                                && cronograma.getCuotas()
                                .size() == 12
                                && cronograma.getCuotas()
                                .stream()
                                .allMatch(cuota ->
                                        cuota.getCronogramaPago()
                                                == cronograma
                                )
                ));
    }

    @Test
    void generarCronograma_sinTasaGeneraSoloCapital() {
        credito.setTasaInteres(null);
        prepararGeneracion();

        CronogramaResponse response =
                cronogramaPagoService
                        .generarCronograma(1L);

        assertEquals(
                10000.0,
                response.getMontoTotalProgramado(),
                0.001
        );
    }

    @Test
    void generarCronograma_unaCuotaConservaTotales() {
        credito.setMontoAprobado(1000.01);
        credito.setTasaInteres(10.0);
        credito.setPlazoMeses(1);

        prepararGeneracion();

        CronogramaResponse response =
                cronogramaPagoService
                        .generarCronograma(1L);

        assertEquals(1, response.getNumeroCuotas());
        assertEquals(
                1100.01,
                response.getMontoTotalProgramado(),
                0.001
        );

        verify(cronogramaPagoRepository)
                .save(argThat(cronograma -> {
                    Cuota cuota =
                            cronograma.getCuotas()
                                    .getFirst();

                    return cronograma.getCuotas()
                            .size() == 1
                            && cuota.getCapitalProgramado()
                            .doubleValue() == 1000.01
                            && cuota.getInteresProgramado()
                            .doubleValue() == 100.00;
                }));
    }

    @Test
    void generarCronograma_creditoNoEncontrado() {
        when(creditoRepository.findById(1L))
                .thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> cronogramaPagoService
                        .generarCronograma(1L)
        );
    }

    @Test
    void generarCronograma_rechazaSiYaExisteHistorial() {
        when(creditoRepository.findById(1L))
                .thenReturn(Optional.of(credito));

        when(cronogramaPagoRepository
                .existsByCredito(credito))
                .thenReturn(true);

        assertThrows(
                ReglaNegocioException.class,
                () -> cronogramaPagoService
                        .generarCronograma(1L)
        );

        verify(cronogramaPagoRepository, never())
                .save(any(CronogramaPago.class));
    }

    @Test
    void obtenerCronograma_devuelveElMasReciente() {
        CronogramaPago reciente =
                crearCronograma(2L);

        when(creditoRepository.findById(1L))
                .thenReturn(Optional.of(credito));

        when(cronogramaPagoRepository
                .findTopByCreditoOrderByIdCronogramaDesc(
                        credito
                ))
                .thenReturn(Optional.of(reciente));

        CronogramaResponse response =
                cronogramaPagoService
                        .obtenerCronogramaPorCredito(1L);

        assertEquals(
                2L,
                response.getIdCronograma()
        );
    }

    @Test
    void obtenerCronograma_rechazaSiNoExiste() {
        when(creditoRepository.findById(1L))
                .thenReturn(Optional.of(credito));

        when(cronogramaPagoRepository
                .findTopByCreditoOrderByIdCronogramaDesc(
                        credito
                ))
                .thenReturn(Optional.empty());

        assertThrows(
                ReglaNegocioException.class,
                () -> cronogramaPagoService
                        .obtenerCronogramaPorCredito(1L)
        );
    }

    @Test
    void listarCuotas_devuelveCuotasDelUltimoCronograma() {
        CronogramaPago reciente =
                crearCronograma(2L);

        Cuota cuota = new Cuota();
        cuota.setIdCuota(20L);
        cuota.setNumeroCuota(1);
        cuota.setFechaVencimiento(
                LocalDate.now(
                        TimeConfig.ZONA_NEGOCIO
                ).plusMonths(1)
        );
        cuota.setCapitalProgramado(500.0);
        cuota.setInteresProgramado(50.0);
        cuota.setMoraGenerada(0.0);
        cuota.setMontoPagado(0.0);
        cuota.setSaldoPendiente(550.0);
        cuota.setEstadoCuota(
                EstadoCuota.PENDIENTE
        );
        cuota.setCronogramaPago(reciente);

        when(creditoRepository.findById(1L))
                .thenReturn(Optional.of(credito));

        when(cronogramaPagoRepository
                .findTopByCreditoOrderByIdCronogramaDesc(
                        credito
                ))
                .thenReturn(Optional.of(reciente));

        when(cuotaRepository
                .findByCronogramaPago(reciente))
                .thenReturn(List.of(cuota));

        List<CuotaResponse> responses =
                cronogramaPagoService
                        .listarCuotasPorCredito(1L);

        assertEquals(1, responses.size());
        assertEquals(
                20L,
                responses.getFirst().getIdCuota()
        );
        assertEquals(
                550.0,
                responses.getFirst()
                        .getTotalProgramado(),
                0.001
        );
    }


    @Test
    void listarHistorial_distingueActualEHistoricos() {
        CronogramaPago actual =
                crearCronograma(3L);

        CronogramaPago historico =
                crearCronograma(2L);

        historico.setEstadoCronograma(
                EstadoCronograma.REPROGRAMADO
        );

        when(creditoRepository.findById(1L))
                .thenReturn(Optional.of(credito));

        when(cronogramaPagoRepository
                .findByCreditoOrderByIdCronogramaDesc(
                        credito
                ))
                .thenReturn(
                        List.of(actual, historico)
                );

        List<CronogramaResponse> responses =
                cronogramaPagoService
                        .listarHistorialPorCredito(1L);

        assertEquals(2, responses.size());
        assertEquals(
                3L,
                responses.getFirst()
                        .getIdCronograma()
        );
        assertTrue(
                responses.getFirst().isActual()
        );
        assertTrue(
                responses.getFirst().isVigente()
        );
        assertTrue(
                responses.get(1).isReprogramado()
        );
        assertEquals(
                false,
                responses.get(1).isActual()
        );
    }

    @Test
    void listarHistorial_rechazaHistorialVacio() {
        when(creditoRepository.findById(1L))
                .thenReturn(Optional.of(credito));

        when(cronogramaPagoRepository
                .findByCreditoOrderByIdCronogramaDesc(
                        credito
                ))
                .thenReturn(List.of());

        assertThrows(
                ReglaNegocioException.class,
                () -> cronogramaPagoService
                        .listarHistorialPorCredito(1L)
        );
    }

    private void prepararGeneracion() {
        when(creditoRepository.findById(1L))
                .thenReturn(Optional.of(credito));

        when(cronogramaPagoRepository
                .existsByCredito(credito))
                .thenReturn(false);

        when(cronogramaPagoRepository
                .save(any(CronogramaPago.class)))
                .thenAnswer(invocation -> {
                    CronogramaPago cronograma =
                            invocation.getArgument(0);

                    cronograma.setIdCronograma(1L);
                    return cronograma;
                });
    }

    private CronogramaPago crearCronograma(Long id) {
        LocalDate hoy =
                LocalDate.now(TimeConfig.ZONA_NEGOCIO);

        CronogramaPago cronograma =
                new CronogramaPago();

        cronograma.setIdCronograma(id);
        cronograma.setCredito(credito);
        cronograma.setNumeroCuotas(12);
        cronograma.setFechaGeneracion(hoy);
        cronograma.setFechaPrimerVencimiento(
                hoy.plusMonths(1)
        );
        cronograma.setMontoTotalProgramado(
                11200.0
        );
        cronograma.setEstadoCronograma(
                EstadoCronograma.GENERADO
        );

        assertTrue(cronograma.estaVigente());

        return cronograma;
    }
}
