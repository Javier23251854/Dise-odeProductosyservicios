package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.config.TimeConfig;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Credito;
import pe.edu.utp.microcreditos.model.CronogramaPago;
import pe.edu.utp.microcreditos.model.Cuota;
import pe.edu.utp.microcreditos.model.Mora;
import pe.edu.utp.microcreditos.model.Pago;
import pe.edu.utp.microcreditos.model.enums.EstadoCredito;
import pe.edu.utp.microcreditos.patron.singleton.NormalizadorOperacionSingleton;
import pe.edu.utp.microcreditos.record.PagoRequest;
import pe.edu.utp.microcreditos.record.PagoResponse;
import pe.edu.utp.microcreditos.repository.CreditoRepository;
import pe.edu.utp.microcreditos.repository.CronogramaPagoRepository;
import pe.edu.utp.microcreditos.repository.CuotaRepository;
import pe.edu.utp.microcreditos.repository.MoraRepository;
import pe.edu.utp.microcreditos.repository.PagoRepository;
import pe.edu.utp.microcreditos.service.MoraService;
import pe.edu.utp.microcreditos.service.PagoService;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PagoServiceImpl implements PagoService {

    private static final NormalizadorOperacionSingleton
            NORMALIZADOR_OPERACION =
            NormalizadorOperacionSingleton.getInstance();

    private final PagoRepository pagoRepository;
    private final CuotaRepository cuotaRepository;
    private final CreditoRepository creditoRepository;
    private final CronogramaPagoRepository
            cronogramaPagoRepository;
    private final MoraRepository moraRepository;
    private final MoraService moraService;

    @Override
    @Transactional
    public PagoResponse registrarPago(PagoRequest request) {
        validarSolicitudPago(request);
        validarNumeroOperacionUnico(
                request.getNumeroOperacion()
        );

        Cuota cuota = cuotaRepository
                .findById(request.getIdCuota())
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                "Cuota",
                                request.getIdCuota()
                        )
                );

        CronogramaPago cronograma =
                obtenerCronogramaValido(cuota);

        validarCronogramaPagable(cronograma);

        Credito credito = cronograma.getCredito();
        validarEstadoCredito(credito);

        LocalDate fechaPago =
                LocalDate.now(TimeConfig.ZONA_NEGOCIO);

        Mora mora = obtenerMoraAplicable(
                cuota,
                fechaPago
        );

        BigDecimal montoRecibido =
                DecimalUtils.money(
                        request.getMontoPagado()
                );

        if (mora != null && mora.estaGenerada()) {
            prepararCuotaConMora(
                    cuota,
                    mora,
                    montoRecibido
            );
        } else {
            cuota.calcularSaldoPendiente();
        }

        validarMontoContraSaldo(
                montoRecibido,
                cuota
        );

        SaldosPendientes saldosAntes =
                obtenerSaldosPendientes(cuota);

        Pago pago = construirPago(
                request,
                cuota,
                montoRecibido,
                fechaPago
        );

        aplicarPagoDeDominio(pago);

        registrarDistribucion(
                pago,
                saldosAntes,
                obtenerSaldosPendientes(cuota)
        );

        cerrarMoraPagadaSiCorresponde(
                mora,
                montoRecibido
        );

        cuotaRepository.save(cuota);

        BigDecimal nuevoSaldoCapital =
                calcularSaldoCapital(cronograma);

        credito.actualizarSaldo(nuevoSaldoCapital);

        /*
         * El cronograma realiza su propia transición a FINALIZADO.
         * Esto también permite cancelar correctamente créditos que
         * se encontraban en estado REPROGRAMADO.
         */
        if (cronograma.finalizarSiCorresponde()) {
            credito.actualizarSaldo(
                    DecimalUtils.ZERO_MONEY
            );
        }

        creditoRepository.save(credito);
        cronogramaPagoRepository.save(cronograma);

        Pago guardado = pagoRepository.save(pago);

        return mapToResponse(
                guardado,
                credito
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<PagoResponse> listarPagosPorCuota(
            Long idCuota) {

        Cuota cuota = cuotaRepository
                .findById(idCuota)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                "Cuota",
                                idCuota
                        )
                );

        CronogramaPago cronograma =
                obtenerCronogramaValido(cuota);

        Credito credito = cronograma.getCredito();

        return pagoRepository.findByCuota(cuota)
                .stream()
                .map(pago ->
                        mapToResponse(
                                pago,
                                credito
                        )
                )
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PagoResponse> listarPagosPorRangoFechas(
            LocalDate fechaInicio,
            LocalDate fechaFin) {

        if (fechaInicio == null
                || fechaFin == null
                || fechaFin.isBefore(fechaInicio)) {

            throw new ReglaNegocioException(
                    "Rango de fechas inválido"
            );
        }

        return pagoRepository
                .findByFechaPagoBetween(
                        fechaInicio,
                        fechaFin
                )
                .stream()
                .map(pago -> {
                    Cuota cuota = pago.getCuota();
                    CronogramaPago cronograma =
                            obtenerCronogramaValido(cuota);

                    return mapToResponse(
                            pago,
                            cronograma.getCredito()
                    );
                })
                .toList();
    }

    private void validarSolicitudPago(
            PagoRequest request) {

        if (request == null) {
            throw new ReglaNegocioException(
                    "Los datos del pago son obligatorios"
            );
        }

        if (request.getIdCuota() == null) {
            throw new ReglaNegocioException(
                    "El identificador de la cuota "
                            + "es obligatorio"
            );
        }

        if (request.getMontoPagado() == null
                || request.getMontoPagado() <= 0) {

            throw new ReglaNegocioException(
                    "El monto pagado debe ser mayor a cero"
            );
        }

        if (request.getMedioPago() == null
                || request.getMedioPago().isBlank()) {

            throw new ReglaNegocioException(
                    "El medio de pago es obligatorio"
            );
        }

        if (request.getNumeroOperacion() == null
                || request.getNumeroOperacion().isBlank()) {

            throw new ReglaNegocioException(
                    "El número de operación es obligatorio"
            );
        }
    }

    private void validarNumeroOperacionUnico(
            String numeroOperacion) {

        String numeroNormalizado =
                NORMALIZADOR_OPERACION
                        .normalizarNumeroOperacion(
                                numeroOperacion
                        );

        if (pagoRepository.existsByNumeroOperacion(
                numeroNormalizado
        )) {
            throw new ReglaNegocioException(
                    "El número de operación ya fue registrado"
            );
        }
    }

    private CronogramaPago obtenerCronogramaValido(
            Cuota cuota) {

        if (cuota == null
                || cuota.getCronogramaPago() == null
                || cuota.getCronogramaPago()
                .getCredito() == null) {

            throw new ReglaNegocioException(
                    "La cuota no está asociada "
                            + "correctamente a un crédito"
            );
        }

        return cuota.getCronogramaPago();
    }

    private void validarCronogramaPagable(
            CronogramaPago cronograma) {

        if (cronograma.estaReprogramado()) {
            throw new ReglaNegocioException(
                    "No se pueden registrar pagos sobre "
                            + "un cronograma reprogramado"
            );
        }
    }

    private SaldosPendientes obtenerSaldosPendientes(
            Cuota cuota) {

        return new SaldosPendientes(
                cuota.obtenerMoraPendienteDecimal(),
                cuota.obtenerInteresPendienteDecimal(),
                cuota.obtenerCapitalPendienteDecimal()
        );
    }

    private void registrarDistribucion(
            Pago pago,
            SaldosPendientes antes,
            SaldosPendientes despues) {

        BigDecimal aplicadoMora =
                DecimalUtils.money(
                        antes.mora().subtract(
                                despues.mora()
                        )
                );

        BigDecimal aplicadoInteres =
                DecimalUtils.money(
                        antes.interes().subtract(
                                despues.interes()
                        )
                );

        BigDecimal aplicadoCapital =
                DecimalUtils.money(
                        antes.capital().subtract(
                                despues.capital()
                        )
                );

        try {
            pago.registrarDistribucion(
                    aplicadoMora,
                    aplicadoInteres,
                    aplicadoCapital
            );
        } catch (IllegalArgumentException exception) {
            throw new ReglaNegocioException(
                    exception.getMessage()
            );
        }
    }

    private void validarEstadoCredito(Credito credito) {
        if (credito.estaCancelado()) {
            throw new ReglaNegocioException(
                    "No se pueden registrar pagos "
                            + "sobre un crédito cancelado"
            );
        }

        if (!credito.estaDesembolsado()
                && !EstadoCredito.REPROGRAMADO.equals(
                credito.getEstadoCredito()
        )) {

            throw new ReglaNegocioException(
                    "Solo se pueden registrar pagos "
                            + "sobre créditos desembolsados "
                            + "o reprogramados"
            );
        }
    }

    /**
     * Si la cuota está vencida y todavía no tiene mora,
     * la genera antes de aceptar el pago.
     */
    private Mora obtenerMoraAplicable(
            Cuota cuota,
            LocalDate fechaPago) {

        Optional<Mora> existente =
                moraRepository.findByCuota(cuota);

        if (existente.isPresent()
                && existente.get().estaGenerada()) {

            return existente.get();
        }

        if (!cuota.estaVencida(fechaPago)
                || existente
                .map(Mora::estaCerrada)
                .orElse(false)) {

            return null;
        }

        moraService.calcularMoraDeCuota(
                cuota.getIdCuota()
        );

        return moraRepository.findByCuota(cuota)
                .orElseThrow(() ->
                        new ReglaNegocioException(
                                "La mora fue calculada, "
                                        + "pero no pudo recuperarse"
                        )
                );
    }

    private void prepararCuotaConMora(
            Cuota cuota,
            Mora mora,
            BigDecimal montoRecibido) {

        BigDecimal montoMora =
                mora.getMontoMora();

        if (!DecimalUtils.isPositive(montoMora)) {
            throw new ReglaNegocioException(
                    "La mora generada tiene "
                            + "un monto inválido"
            );
        }

        if (montoRecibido.compareTo(montoMora) < 0) {
            throw new ReglaNegocioException(
                    "El monto pagado (S/"
                            + montoRecibido
                            + ") no cubre la mora generada (S/"
                            + montoMora
                            + "). Debe pagar primero la mora."
            );
        }

        cuota.setMoraGenerada(montoMora);
        cuota.calcularSaldoPendiente();
    }

    private void validarMontoContraSaldo(
            BigDecimal montoRecibido,
            Cuota cuota) {

        if (!cuota.tieneSaldoPendiente()) {
            throw new ReglaNegocioException(
                    "La cuota ya se encuentra pagada"
            );
        }

        if (montoRecibido.compareTo(
                cuota.getSaldoPendiente()
        ) > 0) {

            throw new ReglaNegocioException(
                    "El monto pagado (S/"
                            + montoRecibido
                            + ") no puede exceder "
                            + "el saldo pendiente de la cuota (S/"
                            + cuota.getSaldoPendiente()
                            + ")"
            );
        }
    }

    private Pago construirPago(
            PagoRequest request,
            Cuota cuota,
            BigDecimal montoRecibido,
            LocalDate fechaPago) {

        Pago pago = new Pago();
        pago.setCuota(cuota);
        pago.setMontoPagado(montoRecibido);
        pago.setMedioPago(
                NORMALIZADOR_OPERACION
                        .normalizarMedioPago(
                                request.getMedioPago()
                        )
        );
        pago.setNumeroOperacion(
                NORMALIZADOR_OPERACION
                        .normalizarNumeroOperacion(
                                request.getNumeroOperacion()
                        )
        );
        pago.setObservacion(
                request.getObservacion()
        );
        pago.setFechaPago(fechaPago);

        return pago;
    }

    private void aplicarPagoDeDominio(Pago pago) {
        try {
            pago.aplicarPago();
        } catch (IllegalArgumentException exception) {
            throw new ReglaNegocioException(
                    exception.getMessage()
            );
        }
    }

    private void cerrarMoraPagadaSiCorresponde(
            Mora mora,
            BigDecimal montoRecibido) {

        if (mora == null || !mora.estaGenerada()) {
            return;
        }

        if (montoRecibido.compareTo(
                mora.getMontoMora()
        ) >= 0) {

            mora.marcarPagada();
            moraRepository.save(mora);
        }
    }

    private BigDecimal calcularSaldoCapital(
            CronogramaPago cronograma) {

        if (cronograma.getCuotas() == null) {
            return DecimalUtils.ZERO_MONEY;
        }

        return DecimalUtils.money(
                cronograma.getCuotas()
                        .stream()
                        .map(
                                Cuota::
                                        obtenerCapitalPendienteDecimal
                        )
                        .reduce(
                                BigDecimal.ZERO,
                                BigDecimal::add
                        )
        );
    }

    private PagoResponse mapToResponse(
            Pago pago,
            Credito credito) {

        PagoResponse response =
                new PagoResponse();

        response.setIdPago(pago.getIdPago());
        response.setFechaPago(pago.getFechaPago());
        response.setMontoPagado(
                DecimalUtils.toDouble(
                        pago.getMontoPagado()
                )
        );
        response.setMontoAplicadoMora(
                DecimalUtils.toDouble(
                        pago.getMontoAplicadoMora()
                )
        );
        response.setMontoAplicadoInteres(
                DecimalUtils.toDouble(
                        pago.getMontoAplicadoInteres()
                )
        );
        response.setMontoAplicadoCapital(
                DecimalUtils.toDouble(
                        pago.getMontoAplicadoCapital()
                )
        );
        response.setSaldoPendienteCuota(
                DecimalUtils.toDouble(
                        pago.getCuota()
                                .getSaldoPendiente()
                )
        );
        response.setMedioPago(
                pago.getMedioPago()
        );
        response.setNumeroOperacion(
                pago.getNumeroOperacion()
        );
        response.setIdCuota(
                pago.getCuota().getIdCuota()
        );
        response.setEstadoCuota(
                pago.getCuota()
                        .getEstadoCuota()
                        .name()
        );
        response.setIdCredito(
                credito.getIdCredito()
        );
        response.setNumeroCredito(
                credito.getNumeroCredito()
        );
        response.setSaldoCapitalCredito(
                DecimalUtils.toDouble(
                        credito.getSaldoCapital()
                )
        );
        response.setEstadoCredito(
                credito.getEstadoCredito().name()
        );

        return response;
    }

    private record SaldosPendientes(
            BigDecimal mora,
            BigDecimal interes,
            BigDecimal capital) {
    }
}
