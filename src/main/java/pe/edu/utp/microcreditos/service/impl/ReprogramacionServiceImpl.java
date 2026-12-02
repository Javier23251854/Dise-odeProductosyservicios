package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.config.TimeConfig;
import pe.edu.utp.microcreditos.exception.EstadoInvalidoException;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Credito;
import pe.edu.utp.microcreditos.model.CronogramaPago;
import pe.edu.utp.microcreditos.model.Cuota;
import pe.edu.utp.microcreditos.model.Mora;
import pe.edu.utp.microcreditos.model.Reprogramacion;
import pe.edu.utp.microcreditos.model.enums.EstadoCronograma;
import pe.edu.utp.microcreditos.model.enums.EstadoReprogramacion;
import pe.edu.utp.microcreditos.record.ReprogramacionRequest;
import pe.edu.utp.microcreditos.record.ReprogramacionResponse;
import pe.edu.utp.microcreditos.repository.CreditoRepository;
import pe.edu.utp.microcreditos.repository.CronogramaPagoRepository;
import pe.edu.utp.microcreditos.repository.CuotaRepository;
import pe.edu.utp.microcreditos.repository.MoraRepository;
import pe.edu.utp.microcreditos.repository.ReprogramacionRepository;
import pe.edu.utp.microcreditos.service.ReprogramacionService;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ReprogramacionServiceImpl
        implements ReprogramacionService {

    private static final String CREDITO = "Credito";
    private static final String REPROGRAMACION =
            "Reprogramacion";
    private static final String CRONOGRAMA =
            "CronogramaPago vigente para el crédito";

    private static final BigDecimal CIEN =
            BigDecimal.valueOf(100);

    private final ReprogramacionRepository
            reprogramacionRepository;
    private final CreditoRepository creditoRepository;
    private final CronogramaPagoRepository
            cronogramaPagoRepository;
    private final CuotaRepository cuotaRepository;
    private final MoraRepository moraRepository;

    @Override
    @Transactional
    public ReprogramacionResponse solicitarReprogramacion(
            ReprogramacionRequest request) {

        validarRequest(request);

        Credito credito = creditoRepository
                .findById(request.getIdCredito())
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                CREDITO,
                                request.getIdCredito()
                        )
                );

        validarCreditoReprogramable(credito);

        boolean existeSolicitudPendiente =
                reprogramacionRepository
                        .existsByCreditoAndEstadoReprogramacion(
                                credito,
                                EstadoReprogramacion.PENDIENTE
                        );

        if (existeSolicitudPendiente) {
            throw new ReglaNegocioException(
                    "El crédito ya tiene una solicitud "
                            + "de reprogramación pendiente"
            );
        }

        Reprogramacion reprogramacion =
                new Reprogramacion();

        reprogramacion.setCredito(credito);
        reprogramacion.setMotivo(
                request.getMotivo().trim()
        );
        reprogramacion.setNuevoPlazoMeses(
                request.getNuevoPlazoMeses()
        );

        try {
            reprogramacion.registrarSolicitud();
        } catch (IllegalArgumentException exception) {
            throw new ReglaNegocioException(
                    exception.getMessage()
            );
        }

        Reprogramacion guardada =
                reprogramacionRepository.save(
                        reprogramacion
                );

        return mapToResponse(guardada);
    }

    @Override
    @Transactional
    public ReprogramacionResponse aprobarReprogramacion(
            Long idReprogramacion) {

        Reprogramacion reprogramacion =
                obtenerReprogramacion(
                        idReprogramacion
                );

        validarReprogramacionPendiente(
                reprogramacion
        );
        validarNuevoPlazo(
                reprogramacion,
                idReprogramacion
        );

        Credito credito =
                reprogramacion.getCredito();

        if (credito == null) {
            throw new ReglaNegocioException(
                    "La reprogramación no está "
                            + "asociada a un crédito"
            );
        }

        validarCreditoReprogramable(credito);

        CronogramaPago cronogramaVigente =
                obtenerCronogramaVigente(credito);

        List<Cuota> cuotasAnteriores =
                cuotaRepository.findByCronogramaPago(
                        cronogramaVigente
                );

        List<Mora> morasReprogramadas =
                obtenerMorasGeneradas(
                        cuotasAnteriores
                );

        BigDecimal montoMora =
                sumarMoras(
                        morasReprogramadas
                );

        reprogramacion.actualizarProyeccion(
                montoMora
        );

        /*
         * Se construye completamente el nuevo cronograma antes de
         * modificar los registros históricos.
         */
        CronogramaPago nuevoCronograma =
                construirNuevoCronograma(
                        credito,
                        reprogramacion
                );

        cuotasAnteriores.stream()
                .filter(cuota ->
                        !cuota.estaPagada()
                )
                .forEach(
                        Cuota::marcarReprogramada
                );

        morasReprogramadas.forEach(
                Mora::marcarReprogramada
        );

        cronogramaVigente.marcarReprogramado();

        try {
            credito.reprogramar(
                    reprogramacion
                            .getNuevoPlazoMeses()
            );

            reprogramacion.aprobar();
        } catch (
                IllegalArgumentException
                | IllegalStateException exception) {

            throw new ReglaNegocioException(
                    exception.getMessage()
            );
        }

        if (!cuotasAnteriores.isEmpty()) {
            cuotaRepository.saveAll(
                    cuotasAnteriores
            );
        }

        if (!morasReprogramadas.isEmpty()) {
            moraRepository.saveAll(
                    morasReprogramadas
            );
        }

        cronogramaPagoRepository.save(
                cronogramaVigente
        );
        cronogramaPagoRepository.save(
                nuevoCronograma
        );
        creditoRepository.save(credito);

        Reprogramacion guardada =
                reprogramacionRepository.save(
                        reprogramacion
                );

        return mapToResponse(guardada);
    }

    @Override
    @Transactional
    public ReprogramacionResponse rechazarReprogramacion(
            Long idReprogramacion) {

        Reprogramacion reprogramacion =
                obtenerReprogramacion(
                        idReprogramacion
                );

        validarReprogramacionPendiente(
                reprogramacion
        );

        try {
            reprogramacion.rechazar();
        } catch (IllegalStateException exception) {
            throw new ReglaNegocioException(
                    exception.getMessage()
            );
        }

        return mapToResponse(
                reprogramacionRepository.save(
                        reprogramacion
                )
        );
    }

    @Override
    @Transactional(readOnly = true)
    public ReprogramacionResponse obtenerPorId(
            Long idReprogramacion) {

        return mapToResponse(
                obtenerReprogramacion(
                        idReprogramacion
                )
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReprogramacionResponse>
    listarPorEstado(String estado) {

        EstadoReprogramacion estadoEnum;

        try {
            estadoEnum =
                    EstadoReprogramacion.valueOf(
                            estado.toUpperCase()
                    );
        } catch (
                IllegalArgumentException
                | NullPointerException exception) {

            throw new EstadoInvalidoException(
                    "EstadoReprogramacion",
                    estado
            );
        }

        return reprogramacionRepository
                .findByEstadoReprogramacion(
                        estadoEnum
                )
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReprogramacionResponse>
    listarPorCredito(Long idCredito) {

        if (idCredito == null) {
            throw new ReglaNegocioException(
                    "El identificador del crédito "
                            + "es obligatorio"
            );
        }

        Credito credito = creditoRepository
                .findById(idCredito)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                CREDITO,
                                idCredito
                        )
                );

        return reprogramacionRepository
                .findByCreditoOrderByFechaSolicitudDesc(
                        credito
                )
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    private CronogramaPago obtenerCronogramaVigente(
            Credito credito) {

        return cronogramaPagoRepository
                .findFirstByCreditoAndEstadoCronogramaOrderByIdCronogramaDesc(
                        credito,
                        EstadoCronograma.GENERADO
                )
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                CRONOGRAMA,
                                "idCredito",
                                String.valueOf(
                                        credito.getIdCredito()
                                )
                        )
                );
    }

    private List<Mora> obtenerMorasGeneradas(
            List<Cuota> cuotas) {

        List<Mora> moras =
                new ArrayList<>();

        cuotas.stream()
                .filter(cuota ->
                        !cuota.estaPagada()
                )
                .forEach(cuota ->
                        moraRepository
                                .findByCuota(cuota)
                                .filter(
                                        Mora::estaGenerada
                                )
                                .ifPresent(moras::add)
                );

        return moras;
    }

    private BigDecimal sumarMoras(
            List<Mora> moras) {

        return DecimalUtils.money(
                moras.stream()
                        .map(Mora::getMontoMora)
                        .map(
                                DecimalUtils::
                                        zeroIfNull
                        )
                        .reduce(
                                BigDecimal.ZERO,
                                BigDecimal::add
                        )
        );
    }

    private CronogramaPago construirNuevoCronograma(
            Credito credito,
            Reprogramacion reprogramacion) {

        BigDecimal saldoCapital =
                DecimalUtils.zeroIfNull(
                        credito.getSaldoCapital()
                );

        BigDecimal tasaInteres =
                BigDecimal.valueOf(
                        credito.getTasaInteres() == null
                                ? 0.0
                                : credito.getTasaInteres()
                );

        BigDecimal interesNuevo =
                DecimalUtils.money(
                        saldoCapital.multiply(
                                tasaInteres
                        ).divide(
                                CIEN,
                                DecimalUtils.MONEY_SCALE,
                                DecimalUtils.MONEY_ROUNDING
                        )
                );

        BigDecimal cargosReprogramados =
                DecimalUtils.zeroIfNull(
                        reprogramacion
                                .getMontoMoraReprogramada()
                );

        BigDecimal interesTotal =
                DecimalUtils.money(
                        interesNuevo.add(
                                cargosReprogramados
                        )
                );

        BigDecimal montoTotal =
                DecimalUtils.money(
                        saldoCapital.add(
                                interesTotal
                        )
                );

        CronogramaPago nuevoCronograma =
                new CronogramaPago();

        nuevoCronograma.setCredito(credito);
        nuevoCronograma.generar(
                reprogramacion
                        .getNuevoPlazoMeses(),
                LocalDate.now(
                        TimeConfig.ZONA_NEGOCIO
                ).plusMonths(1),
                montoTotal
        );

        generarNuevasCuotas(
                nuevoCronograma,
                saldoCapital,
                interesTotal,
                reprogramacion
                        .getNuevoPlazoMeses()
        );

        return nuevoCronograma;
    }

    private void generarNuevasCuotas(
            CronogramaPago cronograma,
            BigDecimal saldoCapital,
            BigDecimal interesTotal,
            int plazoMeses) {

        BigDecimal divisor =
                BigDecimal.valueOf(plazoMeses);

        BigDecimal capitalPorCuota =
                saldoCapital.divide(
                        divisor,
                        DecimalUtils.MONEY_SCALE,
                        DecimalUtils.MONEY_ROUNDING
                );

        BigDecimal interesPorCuota =
                interesTotal.divide(
                        divisor,
                        DecimalUtils.MONEY_SCALE,
                        DecimalUtils.MONEY_ROUNDING
                );

        BigDecimal capitalAcumulado =
                BigDecimal.ZERO;

        BigDecimal interesAcumulado =
                BigDecimal.ZERO;

        for (int numero = 1;
             numero <= plazoMeses;
             numero++) {

            boolean ultimaCuota =
                    numero == plazoMeses;

            BigDecimal capitalCuota =
                    ultimaCuota
                            ? DecimalUtils.money(
                            saldoCapital.subtract(
                                    capitalAcumulado
                            )
                    )
                            : capitalPorCuota;

            BigDecimal interesCuota =
                    ultimaCuota
                            ? DecimalUtils.money(
                            interesTotal.subtract(
                                    interesAcumulado
                            )
                    )
                            : interesPorCuota;

            Cuota cuota = new Cuota();
            cuota.setNumeroCuota(numero);
            cuota.setFechaVencimiento(
                    cronograma
                            .getFechaPrimerVencimiento()
                            .plusMonths(
                                    (long) numero - 1
                            )
            );
            cuota.setCapitalProgramado(
                    capitalCuota
            );
            cuota.setInteresProgramado(
                    interesCuota
            );
            cuota.setMoraGenerada(
                    DecimalUtils.ZERO_MONEY
            );
            cuota.setMontoPagado(
                    DecimalUtils.ZERO_MONEY
            );
            cuota.inicializar();

            cronograma.agregarCuota(cuota);

            capitalAcumulado =
                    capitalAcumulado.add(
                            capitalCuota
                    );

            interesAcumulado =
                    interesAcumulado.add(
                            interesCuota
                    );
        }
    }

    private Reprogramacion obtenerReprogramacion(
            Long idReprogramacion) {

        if (idReprogramacion == null) {
            throw new ReglaNegocioException(
                    "El identificador de la "
                            + "reprogramación es obligatorio"
            );
        }

        return reprogramacionRepository
                .findById(idReprogramacion)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                REPROGRAMACION,
                                idReprogramacion
                        )
                );
    }

    private void validarRequest(
            ReprogramacionRequest request) {

        if (request == null) {
            throw new ReglaNegocioException(
                    "Los datos de la reprogramación "
                            + "son obligatorios"
            );
        }

        if (request.getIdCredito() == null) {
            throw new ReglaNegocioException(
                    "El identificador del crédito "
                            + "es obligatorio"
            );
        }

        if (request.getMotivo() == null
                || request.getMotivo().isBlank()) {

            throw new ReglaNegocioException(
                    "El motivo de la reprogramación "
                            + "es obligatorio"
            );
        }

        if (request.getNuevoPlazoMeses() == null
                || request.getNuevoPlazoMeses() <= 0
                || request.getNuevoPlazoMeses() > 120) {

            throw new ReglaNegocioException(
                    "El nuevo plazo debe estar "
                            + "entre 1 y 120 meses"
            );
        }
    }

    private void validarCreditoReprogramable(
            Credito credito) {

        if (!DecimalUtils.isPositive(
                credito.getSaldoCapital()
        )) {
            throw new ReglaNegocioException(
                    "No se puede reprogramar el crédito ID "
                            + credito.getIdCredito()
                            + " porque no tiene saldo pendiente"
            );
        }

        if (!credito.estaActivo()) {
            throw new ReglaNegocioException(
                    "Solo se pueden reprogramar créditos "
                            + "DESEMBOLSADOS o REPROGRAMADOS"
            );
        }
    }

    private void validarReprogramacionPendiente(
            Reprogramacion reprogramacion) {

        if (!reprogramacion.estaPendiente()) {
            throw new ReglaNegocioException(
                    "Solo se puede procesar una "
                            + "reprogramación en estado PENDIENTE"
            );
        }
    }

    private void validarNuevoPlazo(
            Reprogramacion reprogramacion,
            Long idReprogramacion) {

        if (reprogramacion
                .getNuevoPlazoMeses() == null
                || reprogramacion
                .getNuevoPlazoMeses() <= 0
                || reprogramacion
                .getNuevoPlazoMeses() > 120) {

            throw new ReglaNegocioException(
                    "El nuevo plazo de la "
                            + "reprogramación ID "
                            + idReprogramacion
                            + " no es válido"
            );
        }
    }

    private ReprogramacionResponse mapToResponse(
            Reprogramacion reprogramacion) {

        ReprogramacionResponse response =
                new ReprogramacionResponse();

        response.setIdReprogramacion(
                reprogramacion
                        .getIdReprogramacion()
        );
        response.setFechaSolicitud(
                reprogramacion.getFechaSolicitud()
        );
        response.setMotivo(
                reprogramacion.getMotivo()
        );
        response.setNuevoPlazoMeses(
                reprogramacion
                        .getNuevoPlazoMeses()
        );
        response.setNuevaCuotaReferencial(
                DecimalUtils.toDouble(
                        reprogramacion
                                .getNuevaCuotaReferencial()
                )
        );
        response.setMontoMoraReprogramada(
                DecimalUtils.toDouble(
                        reprogramacion
                                .getMontoMoraReprogramada()
                )
        );
        response.setMontoTotalReprogramado(
                DecimalUtils.toDouble(
                        reprogramacion
                                .getMontoTotalReprogramado()
                )
        );
        response.setEstadoReprogramacion(
                reprogramacion
                        .getEstadoReprogramacion()
                        .name()
        );

        boolean pendiente =
                reprogramacion.estaPendiente();

        boolean aprobada =
                reprogramacion.estaAprobada();

        boolean rechazada =
                reprogramacion.estaRechazada();

        response.setPendiente(pendiente);
        response.setAprobada(aprobada);
        response.setRechazada(rechazada);
        response.setProcesada(
                aprobada || rechazada
        );

        Credito credito =
                reprogramacion.getCredito();

        if (credito != null) {
            response.setIdCredito(
                    credito.getIdCredito()
            );
            response.setNumeroCredito(
                    credito.getNumeroCredito()
            );
            response.setSaldoCapital(
                    DecimalUtils.toDouble(
                            credito.getSaldoCapital()
                    )
            );
        }

        return response;
    }
}
