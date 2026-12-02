package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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
import pe.edu.utp.microcreditos.service.EvaluacionCreditoService;
import pe.edu.utp.microcreditos.service.PerfilClienteService;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class EvaluacionCreditoServiceImpl implements EvaluacionCreditoService {

    private static final String SOLICITUD_NO_ENCONTRADA = "Solicitud no encontrada";
    private static final String EVALUACION_NO_EXISTE = "No existe evaluación para la solicitud";
    private static final String RESULTADO_YA_EXISTE = "Ya existe resultado para esta evaluación";
    private static final int ANTIGUEDAD_MINIMA_MESES = 6;
    private static final int RATIO_SCALE = 8;
    private static final BigDecimal PORCENTAJE_EGRESO_ESTIMADO = new BigDecimal("0.80");
    private static final BigDecimal RATIO_PUNTAJE_ALTO = new BigDecimal("1.00");
    private static final BigDecimal RATIO_PUNTAJE_BUENO = new BigDecimal("0.70");
    private static final BigDecimal RATIO_PUNTAJE_MINIMO = new BigDecimal("0.50");

    private final SolicitudCreditoRepository solicitudCreditoRepository;
    private final EvaluacionCreditoRepository evaluacionCreditoRepository;
    private final ResultadoEvaluacionRepository resultadoEvaluacionRepository;
    private final AnalistaService analistaService;
    private final ReglaEvaluacionRepository reglaEvaluacionRepository;
    private final IngresoRepository ingresoRepository;
    private final HistorialCreditoRepository historialCreditoRepository;
    private final EmpleoRepository empleoRepository;
    private final ParametrosNegocio parametrosNegocio;
    private final PerfilClienteService perfilClienteService;

    @Override
    @Transactional
    public EvaluacionResponse evaluarSolicitud(Long idSolicitud) {
        SolicitudCredito solicitud = solicitudCreditoRepository.findById(idSolicitud)
                .orElseThrow(() -> new RecursoNoEncontradoException(SOLICITUD_NO_ENCONTRADA));

        if (!solicitud.esPendiente()) {
            throw new ReglaNegocioException("Solo se pueden evaluar solicitudes en estado PENDIENTE");
        }

        if (evaluacionCreditoRepository.findBySolicitudCredito(solicitud).isPresent()) {
            throw new ReglaNegocioException("La solicitud ya tiene una evaluación registrada");
        }

        Analista analista =
                analistaService.obtenerAnalistaActivoDisponible();

        Cliente cliente = solicitud.getCliente();

        /*
         * Antes de calcular capacidad y puntaje, se verifica que el
         * expediente del cliente tenga identidad, ubicación,
         * empleo, ingresos, referencia e historial actualizados.
         */
        perfilClienteService.validarParaEvaluacion(
                cliente
        );

        List<Ingreso> ingresos =
                ingresoRepository.findByCliente(cliente);
        BigDecimal ingresoValidado =
                cliente.calcularIngresoTotalMensual(ingresos);

        if (ingresoValidado.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ReglaNegocioException(
                    "El cliente no tiene ingresos registrados. No se puede evaluar."
            );
        }

        BigDecimal montoSolicitado = DecimalUtils.zeroIfNull(solicitud.getMontoSolicitado());
        BigDecimal egresoEstimado = DecimalUtils.money(
                montoSolicitado.multiply(PORCENTAJE_EGRESO_ESTIMADO)
        );

        EvaluacionCredito evaluacion = new EvaluacionCredito();
        evaluacion.setSolicitudCredito(solicitud);
        evaluacion.setAnalista(analista);
        evaluacion.setIngresoValidado(ingresoValidado);
        evaluacion.setEgresoEstimado(egresoEstimado);

        evaluacion.iniciarEvaluacion();
        evaluacion.calcularCapacidadPago();

        int puntaje = evaluarPuntaje(
                evaluacion.getCapacidadPago(),
                montoSolicitado
        );

        evaluacion.asignarPuntaje(puntaje);
        evaluacion.setObservacion(
                "Evaluación generada automáticamente por " + analista.getNombreCompleto()
        );

        evaluacion = evaluacionCreditoRepository.save(evaluacion);

        ResultadoEvaluacion resultado = resultadoEvaluacionRepository
                .findByEvaluacionCredito(evaluacion)
                .orElse(null);

        return construirResponse(evaluacion, resultado);
    }

    @Override
    @Transactional(readOnly = true)
    public EvaluacionResponse obtenerEvaluacionPorSolicitud(Long idSolicitud) {
        SolicitudCredito solicitud = solicitudCreditoRepository.findById(idSolicitud)
                .orElseThrow(() -> new RecursoNoEncontradoException(SOLICITUD_NO_ENCONTRADA));

        EvaluacionCredito evaluacion = evaluacionCreditoRepository
                .findBySolicitudCredito(solicitud)
                .orElseThrow(() -> new RecursoNoEncontradoException(EVALUACION_NO_EXISTE));

        ResultadoEvaluacion resultado = resultadoEvaluacionRepository
                .findByEvaluacionCredito(evaluacion)
                .orElse(null);

        return construirResponse(evaluacion, resultado);
    }

    @Override
    @Transactional
    public EvaluacionResponse registrarResultadoEvaluacion(Long idSolicitud) {
        SolicitudCredito solicitud = solicitudCreditoRepository.findById(idSolicitud)
                .orElseThrow(() -> new RecursoNoEncontradoException(SOLICITUD_NO_ENCONTRADA));

        EvaluacionCredito evaluacion = evaluacionCreditoRepository
                .findBySolicitudCredito(solicitud)
                .orElseThrow(() -> new RecursoNoEncontradoException(EVALUACION_NO_EXISTE));

        if (resultadoEvaluacionRepository.findByEvaluacionCredito(evaluacion).isPresent()) {
            throw new ReglaNegocioException(RESULTADO_YA_EXISTE);
        }

        Cliente cliente = solicitud.getCliente();

        ResultadoEvaluacion resultado = validarAntiguedadLaboral(
                cliente,
                evaluacion,
                solicitud
        );

        if (resultado != null) {
            return construirResponse(evaluacion, resultado);
        }

        HistorialCredito historial = historialCreditoRepository
                .findTopByClienteOrderByFechaConsultaDesc(cliente)
                .orElse(null);

        resultado = validarHistorialCredito(
                cliente,
                evaluacion,
                solicitud,
                historial
        );

        if (resultado != null) {
            return construirResponse(evaluacion, resultado);
        }

        resultado = validarRatioCuotaIngreso(
                evaluacion,
                solicitud
        );

        if (resultado != null) {
            return construirResponse(evaluacion, resultado);
        }

        BigDecimal deudaTotal = historial == null
                ? DecimalUtils.ZERO_MONEY
                : historial.calcularDeudaTotal();

        resultado = evaluarConReglaOConFallback(
                solicitud,
                evaluacion,
                cliente,
                deudaTotal
        );

        solicitudCreditoRepository.save(solicitud);
        resultado = resultadoEvaluacionRepository.save(resultado);

        return construirResponse(evaluacion, resultado);
    }

    private ResultadoEvaluacion validarAntiguedadLaboral(
            Cliente cliente,
            EvaluacionCredito evaluacion,
            SolicitudCredito solicitud) {

        List<Empleo> empleos = empleoRepository.findByCliente(cliente);

        boolean tieneAntiguedadSuficiente = empleos.stream()
                .anyMatch(empleo -> empleo.cumpleAntiguedadMinima(ANTIGUEDAD_MINIMA_MESES));

        if (!tieneAntiguedadSuficiente) {
            String motivo = "Rechazo automático: El cliente no tiene antigüedad laboral mínima de "
                    + ANTIGUEDAD_MINIMA_MESES + " meses.";

            return registrarRechazo(evaluacion, solicitud, motivo);
        }

        return null;
    }

    private ResultadoEvaluacion validarHistorialCredito(
            Cliente cliente,
            EvaluacionCredito evaluacion,
            SolicitudCredito solicitud,
            HistorialCredito historial) {

        if (historial == null) {
            return null;
        }

        if (historial.tieneAtraso()) {
            int puntajeActual = evaluacion.getPuntajeRiesgo() == null
                    ? 0
                    : evaluacion.getPuntajeRiesgo();

            int puntajePenalizado = Math.max(puntajeActual - 20, 0);
            evaluacion.asignarPuntaje(puntajePenalizado);

            String observacionActual = evaluacion.getObservacion() == null
                    ? ""
                    : evaluacion.getObservacion();

            evaluacion.setObservacion(
                    observacionActual + " | Penalización por atraso en historial."
            );

            evaluacionCreditoRepository.save(evaluacion);
        }

        if (!historial.consultaReciente(6)) {
            log.info(
                    "Historial crediticio del cliente {} no es reciente (más de 6 meses).",
                    cliente.getIdCliente()
            );
        }

        if (historial.esRiesgoAlto()) {
            String motivo = "Rechazo automático por historial crediticio de alto riesgo: "
                    + historial.getCalificacion();

            return registrarRechazo(evaluacion, solicitud, motivo);
        }

        return null;
    }

    private ResultadoEvaluacion validarRatioCuotaIngreso(
            EvaluacionCredito evaluacion,
            SolicitudCredito solicitud) {

        if (solicitud.getPlazoMeses() == null || solicitud.getPlazoMeses() <= 0) {
            throw new ReglaNegocioException(
                    "El plazo de la solicitud debe ser mayor a cero"
            );
        }

        BigDecimal ingresoMensual = evaluacion.getIngresoValidado();
        if (ingresoMensual == null || ingresoMensual.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ReglaNegocioException(
                    "El ingreso validado debe ser mayor a cero"
            );
        }

        BigDecimal montoSolicitado = DecimalUtils.zeroIfNull(solicitud.getMontoSolicitado());
        BigDecimal cuotaMensualEstimada = montoSolicitado.divide(
                BigDecimal.valueOf(solicitud.getPlazoMeses()),
                RATIO_SCALE,
                RoundingMode.HALF_UP
        );

        BigDecimal ratioCuotaIngreso = cuotaMensualEstimada.divide(
                ingresoMensual,
                RATIO_SCALE,
                RoundingMode.HALF_UP
        );

        Double ratioConfigurado = parametrosNegocio.getRatioCuotaIngreso();
        if (ratioConfigurado == null || ratioConfigurado <= 0) {
            throw new ReglaNegocioException(
                    "El ratio máximo cuota/ingreso no está configurado correctamente"
            );
        }

        BigDecimal ratioMaximo = BigDecimal.valueOf(ratioConfigurado);

        if (ratioCuotaIngreso.compareTo(ratioMaximo) > 0) {
            String motivo = String.format(
                    "Rechazo: La cuota mensual representa el %.1f%% del ingreso, "
                            + "superando el límite de %.1f%%.",
                    ratioCuotaIngreso.multiply(BigDecimal.valueOf(100)).doubleValue(),
                    ratioMaximo.multiply(BigDecimal.valueOf(100)).doubleValue()
            );

            return registrarRechazo(evaluacion, solicitud, motivo);
        }

        return null;
    }

    private ResultadoEvaluacion registrarRechazo(
            EvaluacionCredito evaluacion,
            SolicitudCredito solicitud,
            String motivo) {

        ResultadoEvaluacion resultado = new ResultadoEvaluacion();
        resultado.setEvaluacionCredito(evaluacion);
        resultado.rechazar(motivo);

        solicitud.cambiarEstado(EstadoSolicitud.RECHAZADA);

        solicitudCreditoRepository.save(solicitud);
        ResultadoEvaluacion resultadoGuardado = resultadoEvaluacionRepository.save(resultado);

        log.info(
                "Solicitud {} rechazada. Resultado guardado. Motivo: {}",
                solicitud.getIdSolicitud(),
                motivo
        );

        return resultadoGuardado;
    }

    private ResultadoEvaluacion evaluarConReglaOConFallback(
            SolicitudCredito solicitud,
            EvaluacionCredito evaluacion,
            Cliente cliente,
            BigDecimal deudaTotal) {

        ReglaEvaluacion regla = reglaEvaluacionRepository
                .findByTipoCreditoAndEstadoRegla(
                        solicitud.getTipoCredito(),
                        EstadoRegla.ACTIVA
                )
                .orElse(null);

        ResultadoEvaluacion resultado = new ResultadoEvaluacion();
        resultado.setEvaluacionCredito(evaluacion);

        if (regla != null) {
            boolean aprobado = regla.cumpleTodas(
                    evaluacion.getIngresoValidado(),
                    evaluacion.getPuntajeRiesgo(),
                    deudaTotal,
                    cliente.calcularEdad()
            );

            if (aprobado) {
                resultado.aprobar(
                        solicitud.getMontoSolicitado(),
                        solicitud.getTipoCredito().getTasaInteresBase(),
                        solicitud.getPlazoMeses(),
                        "Solicitud aprobada. Regla: " + regla.getNombreRegla()
                );
                solicitud.cambiarEstado(EstadoSolicitud.APROBADA);
            } else {
                resultado.rechazar(
                        "Solicitud rechazada por incumplimiento de la regla: "
                                + regla.getNombreRegla()
                );
                solicitud.cambiarEstado(EstadoSolicitud.RECHAZADA);
            }

            return resultado;
        }

        log.warn(
                "No hay regla activa para el tipo de crédito {}. Usando lógica por defecto.",
                solicitud.getTipoCredito().getNombre()
        );

        int puntajeMinimo = obtenerPuntajeMinimoConfigurado();
        boolean capacidadOk = evaluacion.tieneCapacidadPositiva();
        boolean puntajeOk = evaluacion.puntajeAprobatorio(puntajeMinimo);

        if (capacidadOk && puntajeOk) {
            resultado.aprobar(
                    solicitud.getMontoSolicitado(),
                    solicitud.getTipoCredito().getTasaInteresBase(),
                    solicitud.getPlazoMeses(),
                    "Solicitud aprobada por capacidad de pago y puntaje (fallback)."
            );
            solicitud.cambiarEstado(EstadoSolicitud.APROBADA);
        } else {
            resultado.rechazar(
                    "Solicitud rechazada por capacidad de pago insuficiente "
                            + "o puntaje bajo (fallback)."
            );
            solicitud.cambiarEstado(EstadoSolicitud.RECHAZADA);
        }

        return resultado;
    }

    private int obtenerPuntajeMinimoConfigurado() {
        int puntajeConfigurado =
                parametrosNegocio.getPuntajeMinimoAprobatorio();

        if (puntajeConfigurado < 1 || puntajeConfigurado > 100) {
            log.warn(
                    "Puntaje mínimo configurado inválido: {}. Se usará 60.",
                    puntajeConfigurado
            );
            return 60;
        }

        return puntajeConfigurado;
    }

    private int evaluarPuntaje(BigDecimal capacidadPago, BigDecimal montoSolicitado) {
        if (capacidadPago == null
                || montoSolicitado == null
                || montoSolicitado.compareTo(BigDecimal.ZERO) <= 0) {
            return 0;
        }

        BigDecimal ratio = capacidadPago.divide(
                montoSolicitado,
                RATIO_SCALE,
                RoundingMode.HALF_UP
        );

        if (ratio.compareTo(RATIO_PUNTAJE_ALTO) >= 0) {
            return 90;
        }
        if (ratio.compareTo(RATIO_PUNTAJE_BUENO) >= 0) {
            return 75;
        }
        if (ratio.compareTo(RATIO_PUNTAJE_MINIMO) >= 0) {
            return 60;
        }
        return 40;
    }

    private EvaluacionResponse construirResponse(
            EvaluacionCredito evaluacion,
            ResultadoEvaluacion resultado) {

        EvaluacionResponse response = new EvaluacionResponse();
        response.setIdEvaluacion(evaluacion.getIdEvaluacion());
        response.setCapacidadPago(DecimalUtils.toDouble(evaluacion.getCapacidadPago()));
        response.setPuntajeRiesgo(evaluacion.getPuntajeRiesgo());

        if (evaluacion.getAnalista() != null) {
            response.setCodigoAnalista(
                    evaluacion.getAnalista().getCodigoEmpleado()
            );
            response.setNombreAnalista(
                    evaluacion.getAnalista().getNombreCompleto()
            );
        }

        if (resultado != null) {
            response.setDecision(resultado.getDecision().name());
            response.setMontoAprobado(DecimalUtils.toDouble(resultado.getMontoAprobado()));
            response.setPlazoAprobadoMeses(resultado.getPlazoAprobadoMeses());
        }

        return response;
    }
}
