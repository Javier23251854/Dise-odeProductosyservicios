package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.utp.microcreditos.exception.EstadoInvalidoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.Credito;
import pe.edu.utp.microcreditos.model.CronogramaPago;
import pe.edu.utp.microcreditos.model.Cuota;
import pe.edu.utp.microcreditos.model.NotificacionCobranza;
import pe.edu.utp.microcreditos.model.SolicitudCredito;
import pe.edu.utp.microcreditos.model.enums.EstadoCuota;
import pe.edu.utp.microcreditos.model.enums.EstadoNotificacion;
import pe.edu.utp.microcreditos.model.enums.TipoNotificacion;
import pe.edu.utp.microcreditos.record.NotificacionRequest;
import pe.edu.utp.microcreditos.record.NotificacionResponse;
import pe.edu.utp.microcreditos.repository.ClienteRepository;
import pe.edu.utp.microcreditos.repository.CuotaRepository;
import pe.edu.utp.microcreditos.repository.NotificacionCobranzaRepository;
import pe.edu.utp.microcreditos.service.impl.NotificacionServiceImpl;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Month;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificacionServiceTest {

    private static final LocalDate FECHA_BASE =
            LocalDate.of(2026, Month.JULY, 14);

    private static final ZoneId ZONA =
            ZoneId.of("America/Lima");

    @Mock
    private NotificacionCobranzaRepository
            notificacionRepository;

    @Mock
    private CuotaRepository cuotaRepository;

    @Mock
    private ClienteRepository clienteRepository;

    private NotificacionServiceImpl
            notificacionService;

    private Cliente cliente;
    private Cuota cuota;
    private NotificacionRequest request;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(
                FECHA_BASE.atStartOfDay(ZONA)
                        .toInstant(),
                ZONA
        );

        notificacionService =
                new NotificacionServiceImpl(
                        notificacionRepository,
                        cuotaRepository,
                        clienteRepository,
                        clock
                );

        cliente = new Cliente();
        cliente.setIdCliente(1L);
        cliente.setNombres("Ana");
        cliente.setApellidos("Torres");

        cuota = crearCuota(
                1L,
                FECHA_BASE.plusDays(3),
                EstadoCuota.PENDIENTE
        );

        request = new NotificacionRequest();
        request.setIdCliente(1L);
        request.setIdCuota(1L);
        request.setTipoNotificacion(
                TipoNotificacion.RECORDATORIO
        );
        request.setMensaje(
                "Su cuota está próxima a vencer"
        );
    }

    @Test
    void enviarNotificacion_exito() {
        when(clienteRepository.findById(1L))
                .thenReturn(Optional.of(cliente));

        when(cuotaRepository.findById(1L))
                .thenReturn(Optional.of(cuota));

        when(notificacionRepository
                .existsByCuotaAndTipoNotificacionAndFechaNotificacionAfter(
                        cuota,
                        TipoNotificacion.RECORDATORIO,
                        FECHA_BASE.minusDays(7)
                ))
                .thenReturn(false);

        when(notificacionRepository.save(
                any(NotificacionCobranza.class)
        )).thenAnswer(invocation -> {
            NotificacionCobranza notificacion =
                    invocation.getArgument(0);

            notificacion.setIdNotificacion(10L);
            return notificacion;
        });

        NotificacionResponse response =
                notificacionService
                        .enviarNotificacion(request);

        assertEquals(
                10L,
                response.getIdNotificacion()
        );
        assertEquals(
                TipoNotificacion.RECORDATORIO,
                response.getTipoNotificacion()
        );
        assertEquals(
                EstadoNotificacion.ENVIADA,
                response.getEstadoNotificacion()
        );
    }

    @Test
    void enviarNotificacion_normalizaAliasAvisoMora() {
        request.setTipoNotificacion(
                TipoNotificacion.AVISOMORA
        );

        when(clienteRepository.findById(1L))
                .thenReturn(Optional.of(cliente));

        when(cuotaRepository.findById(1L))
                .thenReturn(Optional.of(cuota));

        when(notificacionRepository
                .existsByCuotaAndTipoNotificacionAndFechaNotificacionAfter(
                        cuota,
                        TipoNotificacion.AVISO_MORA,
                        FECHA_BASE.minusDays(7)
                ))
                .thenReturn(false);

        when(notificacionRepository.save(
                any(NotificacionCobranza.class)
        )).thenAnswer(invocation ->
                invocation.getArgument(0)
        );

        NotificacionResponse response =
                notificacionService
                        .enviarNotificacion(request);

        assertEquals(
                TipoNotificacion.AVISO_MORA,
                response.getTipoNotificacion()
        );
    }

    @Test
    void enviarNotificacion_rechazaDuplicada() {
        when(clienteRepository.findById(1L))
                .thenReturn(Optional.of(cliente));

        when(cuotaRepository.findById(1L))
                .thenReturn(Optional.of(cuota));

        when(notificacionRepository
                .existsByCuotaAndTipoNotificacionAndFechaNotificacionAfter(
                        cuota,
                        TipoNotificacion.RECORDATORIO,
                        FECHA_BASE.minusDays(7)
                ))
                .thenReturn(true);

        assertThrows(
                ReglaNegocioException.class,
                () -> notificacionService
                        .enviarNotificacion(request)
        );

        verify(notificacionRepository, never())
                .save(any(NotificacionCobranza.class));
    }

    @Test
    void enviarNotificacion_rechazaClienteDistinto() {
        Cliente otro = new Cliente();
        otro.setIdCliente(2L);

        when(clienteRepository.findById(1L))
                .thenReturn(Optional.of(otro));

        when(cuotaRepository.findById(1L))
                .thenReturn(Optional.of(cuota));

        assertThrows(
                ReglaNegocioException.class,
                () -> notificacionService
                        .enviarNotificacion(request)
        );
    }

    @Test
    void enviarNotificacion_requestNulo() {
        assertThrows(
                ReglaNegocioException.class,
                () -> notificacionService
                        .enviarNotificacion(null)
        );
    }

    @Test
    void schedulerGeneraLosCuatroTipos() {
        Cuota recordatorio = crearCuota(
                10L,
                FECHA_BASE.plusDays(3),
                EstadoCuota.PENDIENTE
        );

        Cuota venceHoy = crearCuota(
                11L,
                FECHA_BASE,
                EstadoCuota.PENDIENTE
        );

        Cuota mora = crearCuota(
                12L,
                FECHA_BASE.minusDays(5),
                EstadoCuota.PENDIENTE
        );

        Cuota prejudicial = crearCuota(
                13L,
                FECHA_BASE.minusDays(35),
                EstadoCuota.PAGO_PARCIAL
        );

        when(cuotaRepository
                .findByFechaVencimientoAndEstadoCuota(
                        FECHA_BASE.plusDays(3),
                        EstadoCuota.PENDIENTE
                ))
                .thenReturn(List.of(recordatorio));

        when(cuotaRepository
                .findByFechaVencimientoAndEstadoCuota(
                        FECHA_BASE,
                        EstadoCuota.PENDIENTE
                ))
                .thenReturn(List.of(venceHoy));

        when(cuotaRepository
                .findByFechaVencimientoBeforeAndEstadoCuotaIn(
                        any(LocalDate.class),
                        any(List.class)
                ))
                .thenReturn(
                        List.of(mora, prejudicial)
                );

        when(notificacionRepository
                .existsByCuotaAndTipoNotificacionAndFechaNotificacionAfter(
                        any(Cuota.class),
                        any(TipoNotificacion.class),
                        any(LocalDate.class)
                ))
                .thenReturn(false);

        when(notificacionRepository.save(
                any(NotificacionCobranza.class)
        )).thenAnswer(invocation ->
                invocation.getArgument(0)
        );

        notificacionService.ejecutarSchedulerManual();

        verify(notificacionRepository, atLeast(4))
                .save(any(NotificacionCobranza.class));

        assertEquals(
                EstadoCuota.VENCIDA,
                mora.getEstadoCuota()
        );

        assertTrue(
                prejudicial.estaPagoParcial()
        );
    }

    @Test
    void schedulerOmiteCuotaSinSaldo() {
        Cuota pagada = crearCuota(
                20L,
                FECHA_BASE.minusDays(5),
                EstadoCuota.PAGADA
        );

        pagada.setMontoPagado(1100.0);
        pagada.calcularSaldoPendiente();

        when(cuotaRepository
                .findByFechaVencimientoAndEstadoCuota(
                        any(LocalDate.class),
                        any(EstadoCuota.class)
                ))
                .thenReturn(List.of());

        when(cuotaRepository
                .findByFechaVencimientoBeforeAndEstadoCuotaIn(
                        any(LocalDate.class),
                        any(List.class)
                ))
                .thenReturn(List.of(pagada));

        notificacionService
                .generarNotificacionesProgramadas();

        verify(notificacionRepository, never())
                .save(any(NotificacionCobranza.class));
    }

    @Test
    void listarPorEstado_incluyeEstadoSolicitado() {
        NotificacionCobranza fallida =
                new NotificacionCobranza();

        fallida.setIdNotificacion(30L);
        fallida.setCliente(cliente);
        fallida.setCuota(cuota);
        fallida.setTipoNotificacion(
                TipoNotificacion.AVISO_MORA
        );
        fallida.setMensaje("No pudo enviarse");
        fallida.setEstadoNotificacion(
                EstadoNotificacion.FALLIDA
        );
        fallida.setFechaNotificacion(FECHA_BASE);

        when(notificacionRepository
                .findByEstadoNotificacion(
                        EstadoNotificacion.FALLIDA
                ))
                .thenReturn(List.of(fallida));

        List<NotificacionResponse> responses =
                notificacionService
                        .listarPorEstado("FALLIDA");

        assertEquals(1, responses.size());
        assertEquals(
                EstadoNotificacion.FALLIDA,
                responses.getFirst()
                        .getEstadoNotificacion()
        );
    }

    @Test
    void listarPorEstado_rechazaEstadoInvalido() {
        assertThrows(
                EstadoInvalidoException.class,
                () -> notificacionService
                        .listarPorEstado("DESCONOCIDO")
        );
    }

    @Test
    void schedulerRechazaCuotaSinClienteAsociado() {
        Cuota incompleta = new Cuota();
        incompleta.setIdCuota(40L);
        incompleta.setNumeroCuota(1);
        incompleta.setFechaVencimiento(
                FECHA_BASE.plusDays(3)
        );
        incompleta.setCapitalProgramado(1000.0);
        incompleta.setInteresProgramado(100.0);
        incompleta.setMoraGenerada(0.0);
        incompleta.setMontoPagado(0.0);
        incompleta.inicializar();

        when(cuotaRepository
                .findByFechaVencimientoAndEstadoCuota(
                        FECHA_BASE.plusDays(3),
                        EstadoCuota.PENDIENTE
                ))
                .thenReturn(List.of(incompleta));

        when(notificacionRepository
                .existsByCuotaAndTipoNotificacionAndFechaNotificacionAfter(
                        any(Cuota.class),
                        any(TipoNotificacion.class),
                        any(LocalDate.class)
                ))
                .thenReturn(false);

        assertThrows(
                ReglaNegocioException.class,
                () -> notificacionService
                        .ejecutarSchedulerManual()
        );
    }

    private Cuota crearCuota(
            Long id,
            LocalDate vencimiento,
            EstadoCuota estado) {

        SolicitudCredito solicitud =
                new SolicitudCredito();

        solicitud.setCliente(cliente);

        Credito credito = new Credito();
        credito.setSolicitudCredito(solicitud);

        CronogramaPago cronograma =
                new CronogramaPago();

        cronograma.setCredito(credito);

        Cuota nueva = new Cuota();
        nueva.setIdCuota(id);
        nueva.setNumeroCuota(id.intValue());
        nueva.setFechaVencimiento(vencimiento);
        nueva.setCapitalProgramado(1000.0);
        nueva.setInteresProgramado(100.0);
        nueva.setMoraGenerada(0.0);
        nueva.setMontoPagado(0.0);
        nueva.setCronogramaPago(cronograma);
        nueva.inicializar();
        nueva.setEstadoCuota(estado);

        return nueva;
    }
}
