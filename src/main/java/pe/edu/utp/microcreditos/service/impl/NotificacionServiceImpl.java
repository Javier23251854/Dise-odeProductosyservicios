package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.exception.EstadoInvalidoException;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.Cuota;
import pe.edu.utp.microcreditos.model.NotificacionCobranza;
import pe.edu.utp.microcreditos.model.enums.EstadoCuota;
import pe.edu.utp.microcreditos.model.enums.EstadoNotificacion;
import pe.edu.utp.microcreditos.model.enums.TipoNotificacion;
import pe.edu.utp.microcreditos.record.NotificacionRequest;
import pe.edu.utp.microcreditos.record.NotificacionResponse;
import pe.edu.utp.microcreditos.repository.ClienteRepository;
import pe.edu.utp.microcreditos.repository.CuotaRepository;
import pe.edu.utp.microcreditos.repository.NotificacionCobranzaRepository;
import pe.edu.utp.microcreditos.service.NotificacionService;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificacionServiceImpl
        implements NotificacionService {

    private static final String CLIENTE = "Cliente";
    private static final String CUOTA = "Cuota";

    private static final long DIAS_RECORDATORIO_ANTES = 3L;
    private static final long DIAS_PREJUDICIAL = 30L;
    private static final long VENTANA_GENERAL = 7L;
    private static final long VENTANA_MORA = 3L;
    private static final long VENTANA_PREJUDICIAL = 15L;

    private static final List<EstadoCuota>
            ESTADOS_COBRANZA = List.of(
            EstadoCuota.PENDIENTE,
            EstadoCuota.VENCIDA,
            EstadoCuota.PAGO_PARCIAL
    );

    private final NotificacionCobranzaRepository
            notificacionRepository;
    private final CuotaRepository cuotaRepository;
    private final ClienteRepository clienteRepository;
    private final Clock clock;

    @Override
    @Transactional
    public NotificacionResponse enviarNotificacion(
            NotificacionRequest request) {

        validarRequest(request);

        Cliente cliente = clienteRepository
                .findById(request.getIdCliente())
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                CLIENTE,
                                request.getIdCliente()
                        )
                );

        Cuota cuota = cuotaRepository
                .findById(request.getIdCuota())
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                CUOTA,
                                request.getIdCuota()
                        )
                );

        Cliente titular =
                obtenerClienteDesdeCuota(cuota);

        validarTitularidad(cliente, titular);

        TipoNotificacion tipo =
                request.getTipoNotificacion()
                        .normalizar();

        LocalDate hoy = LocalDate.now(clock);

        validarNoDuplicada(
                cuota,
                tipo,
                hoy.minusDays(VENTANA_GENERAL)
        );

        NotificacionCobranza guardada =
                crearYEnviar(
                        titular,
                        cuota,
                        tipo,
                        request.getMensaje()
                );

        return mapToResponse(guardada);
    }

    @Override
    @Scheduled(cron = "${app.jobs.notificaciones.cron:-}", zone = "America/Lima")
    @Transactional
    public void generarNotificacionesProgramadas() {
        LocalDate hoy = LocalDate.now(clock);

        log.info(
                "Ejecutando scheduler de notificaciones - {}",
                hoy
        );

        ejecutarLogicaNotificaciones(hoy);
    }

    @Override
    @Transactional
    public void ejecutarSchedulerManual() {
        LocalDate hoy = LocalDate.now(clock);

        log.info(
                "Ejecutando scheduler MANUAL "
                        + "de notificaciones - {}",
                hoy
        );

        ejecutarLogicaNotificaciones(hoy);
    }

    @Override
    @Transactional(readOnly = true)
    public List<NotificacionResponse> listarPorCliente(
            Long idCliente) {

        Cliente cliente = clienteRepository
                .findById(idCliente)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                CLIENTE,
                                idCliente
                        )
                );

        return notificacionRepository
                .findByClienteAndEstadoNotificacion(
                        cliente,
                        EstadoNotificacion.ENVIADA
                )
                .stream()
                .filter(NotificacionCobranza::estaEnviada)
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<NotificacionResponse> listarPorEstado(
            String estado) {

        EstadoNotificacion estadoEnum;

        try {
            estadoEnum =
                    EstadoNotificacion.valueOf(
                            estado.toUpperCase()
                    );
        } catch (
                IllegalArgumentException
                | NullPointerException exception) {

            throw new EstadoInvalidoException(
                    "EstadoNotificacion",
                    estado
            );
        }

        return notificacionRepository
                .findByEstadoNotificacion(estadoEnum)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    private void ejecutarLogicaNotificaciones(
            LocalDate hoy) {

        procesarRecordatorios(hoy);
        procesarVencimientos(hoy);
        procesarCobranza(hoy);
    }

    private void procesarRecordatorios(LocalDate hoy) {
        LocalDate fechaObjetivo =
                hoy.plusDays(DIAS_RECORDATORIO_ANTES);

        List<Cuota> cuotas = cuotaRepository
                .findByFechaVencimientoAndEstadoCuota(
                        fechaObjetivo,
                        EstadoCuota.PENDIENTE
                );

        for (Cuota cuota : cuotas) {
            crearProgramadaSiCorresponde(
                    cuota,
                    TipoNotificacion.RECORDATORIO,
                    hoy.minusDays(VENTANA_GENERAL),
                    "Recordatorio: Su cuota N°"
                            + cuota.getNumeroCuota()
                            + " vence el "
                            + cuota.getFechaVencimiento()
                            + ". Monto total: S/"
                            + cuota.obtenerTotalProgramado()
            );
        }
    }

    private void procesarVencimientos(LocalDate hoy) {
        List<Cuota> cuotas = cuotaRepository
                .findByFechaVencimientoAndEstadoCuota(
                        hoy,
                        EstadoCuota.PENDIENTE
                );

        for (Cuota cuota : cuotas) {
            crearProgramadaSiCorresponde(
                    cuota,
                    TipoNotificacion.AVISO_VENCIMIENTO,
                    hoy.minusDays(VENTANA_GENERAL),
                    "Su cuota N°"
                            + cuota.getNumeroCuota()
                            + " vence hoy. Saldo pendiente: S/"
                            + cuota.getSaldoPendiente()
            );
        }
    }

    private void procesarCobranza(LocalDate hoy) {
        List<Cuota> cuotas = cuotaRepository
                .findByFechaVencimientoBeforeAndEstadoCuotaIn(
                        hoy,
                        ESTADOS_COBRANZA
                );

        for (Cuota cuota : cuotas) {
            if (!cuota.tieneSaldoPendiente()) {
                continue;
            }

            cuota.marcarVencidaSiCorresponde(hoy);
            cuotaRepository.save(cuota);

            long diasAtraso = ChronoUnit.DAYS.between(
                    cuota.getFechaVencimiento(),
                    hoy
            );

            TipoNotificacion tipo =
                    diasAtraso >= DIAS_PREJUDICIAL
                            ? TipoNotificacion
                              .COBRANZA_PREJUDICIAL
                            : TipoNotificacion.AVISO_MORA;

            long ventana;

            if (tipo == TipoNotificacion.COBRANZA_PREJUDICIAL) {
                ventana = VENTANA_PREJUDICIAL;
            } else if (tipo.esCobranza()) {
                ventana = VENTANA_MORA;
            } else {
                ventana = VENTANA_GENERAL;
            }

            String mensaje = tipo
                    == TipoNotificacion.COBRANZA_PREJUDICIAL
                    ? construirMensajePrejudicial(
                    cuota,
                    diasAtraso
            )
                    : construirMensajeMora(
                    cuota,
                    diasAtraso
            );

            crearProgramadaSiCorresponde(
                    cuota,
                    tipo,
                    hoy.minusDays(ventana),
                    mensaje
            );
        }
    }

    private void crearProgramadaSiCorresponde(
            Cuota cuota,
            TipoNotificacion tipo,
            LocalDate fechaLimite,
            String mensaje) {

        TipoNotificacion normalizado =
                tipo.normalizar();

        boolean duplicada = notificacionRepository
                .existsByCuotaAndTipoNotificacionAndFechaNotificacionAfter(
                        cuota,
                        normalizado,
                        fechaLimite
                );

        if (duplicada) {
            return;
        }

        Cliente cliente =
                obtenerClienteDesdeCuota(cuota);

        crearYEnviar(
                cliente,
                cuota,
                normalizado,
                mensaje
        );

        log.info(
                "Notificación {} enviada para cuota ID: {}",
                normalizado,
                cuota.getIdCuota()
        );
    }

    private NotificacionCobranza crearYEnviar(
            Cliente cliente,
            Cuota cuota,
            TipoNotificacion tipo,
            String mensaje) {

        NotificacionCobranza notificacion =
                new NotificacionCobranza();

        notificacion.setCliente(cliente);
        notificacion.setCuota(cuota);
        notificacion.setTipoNotificacion(
                tipo.normalizar()
        );
        notificacion.setMensaje(mensaje.trim());
        notificacion.marcarEnviada();

        NotificacionCobranza guardada =
                notificacionRepository.save(
                        notificacion
                );

        if (!guardada.estaEnviada()) {

            throw new ReglaNegocioException(
                    "La notificación no pudo "
                            + "ser marcada como enviada"
            );
        }

        return guardada;
    }

    private void validarNoDuplicada(
            Cuota cuota,
            TipoNotificacion tipo,
            LocalDate fechaLimite) {

        boolean duplicada = notificacionRepository
                .existsByCuotaAndTipoNotificacionAndFechaNotificacionAfter(
                        cuota,
                        tipo,
                        fechaLimite
                );

        if (duplicada) {
            throw new ReglaNegocioException(
                    "Ya se envió una notificación "
                            + "de este tipo para esta cuota "
                            + "recientemente"
            );
        }
    }

    private void validarRequest(
            NotificacionRequest request) {

        if (request == null) {
            throw new ReglaNegocioException(
                    "Los datos de la notificación "
                            + "son obligatorios"
            );
        }

        if (request.getIdCliente() == null) {
            throw new ReglaNegocioException(
                    "El identificador del cliente "
                            + "es obligatorio"
            );
        }

        if (request.getIdCuota() == null) {
            throw new ReglaNegocioException(
                    "El identificador de la cuota "
                            + "es obligatorio"
            );
        }

        if (request.getTipoNotificacion() == null) {
            throw new ReglaNegocioException(
                    "El tipo de notificación "
                            + "es obligatorio"
            );
        }

        if (request.getMensaje() == null
                || request.getMensaje().isBlank()) {

            throw new ReglaNegocioException(
                    "El mensaje de la notificación "
                            + "es obligatorio"
            );
        }
    }

    private void validarTitularidad(
            Cliente solicitado,
            Cliente titular) {

        if (solicitado.getIdCliente() == null
                || titular.getIdCliente() == null
                || !solicitado.getIdCliente().equals(
                titular.getIdCliente()
        )) {

            throw new ReglaNegocioException(
                    "La cuota no pertenece "
                            + "al cliente indicado"
            );
        }
    }

    private Cliente obtenerClienteDesdeCuota(
            Cuota cuota) {

        if (cuota == null
                || cuota.getCronogramaPago() == null
                || cuota.getCronogramaPago()
                .getCredito() == null
                || cuota.getCronogramaPago()
                .getCredito()
                .getSolicitudCredito() == null
                || cuota.getCronogramaPago()
                .getCredito()
                .getSolicitudCredito()
                .getCliente() == null) {

            throw new ReglaNegocioException(
                    "La cuota no tiene un cliente "
                            + "válido asociado"
            );
        }

        return cuota.getCronogramaPago()
                .getCredito()
                .getSolicitudCredito()
                .getCliente();
    }

    private String construirMensajeMora(
            Cuota cuota,
            long diasAtraso) {

        String situacion = cuota.estaPagoParcial()
                ? "con un pago parcial registrado"
                : "sin pago registrado";

        return "ALERTA DE MORA: Su cuota N°"
                + cuota.getNumeroCuota()
                + " tiene "
                + diasAtraso
                + " día(s) de atraso, "
                + situacion
                + ". Saldo pendiente: S/"
                + cuota.getSaldoPendiente()
                + ". Evite cargos adicionales.";
    }

    private String construirMensajePrejudicial(
            Cuota cuota,
            long diasAtraso) {

        return "COBRANZA PREJUDICIAL: La cuota N°"
                + cuota.getNumeroCuota()
                + " registra "
                + diasAtraso
                + " día(s) de atraso y un saldo de S/"
                + cuota.getSaldoPendiente()
                + ". Comuníquese para regularizar "
                + "o evaluar una reprogramación.";
    }

    private NotificacionResponse mapToResponse(
            NotificacionCobranza notificacion) {

        NotificacionResponse response =
                new NotificacionResponse();

        response.setIdNotificacion(
                notificacion.getIdNotificacion()
        );
        response.setFechaNotificacion(
                notificacion.getFechaNotificacion()
        );
        response.setTipoNotificacion(
                notificacion.getTipoNotificacion()
        );
        response.setMensaje(
                notificacion.getMensaje()
        );
        response.setEstadoNotificacion(
                notificacion.getEstadoNotificacion()
        );

        if (notificacion.getCliente() != null) {
            response.setNombreCliente(
                    notificacion.getCliente()
                            .getNombreCompleto()
            );
        }

        if (notificacion.getCuota() != null) {
            response.setNumeroCuota(
                    notificacion.getCuota()
                            .getNumeroCuota()
            );
        }

        return response;
    }
}
