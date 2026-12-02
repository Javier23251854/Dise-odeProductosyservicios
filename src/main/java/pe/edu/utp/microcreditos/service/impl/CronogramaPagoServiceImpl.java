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
import pe.edu.utp.microcreditos.record.CronogramaResponse;
import pe.edu.utp.microcreditos.record.CuotaResponse;
import pe.edu.utp.microcreditos.repository.CreditoRepository;
import pe.edu.utp.microcreditos.repository.CronogramaPagoRepository;
import pe.edu.utp.microcreditos.repository.CuotaRepository;
import pe.edu.utp.microcreditos.service.CronogramaPagoService;
import pe.edu.utp.microcreditos.patron.factory.CreditoFactory;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CronogramaPagoServiceImpl
        implements CronogramaPagoService {

    private static final String CREDITO = "Credito";
    private static final BigDecimal CIEN =
            BigDecimal.valueOf(100);

    private final CreditoRepository creditoRepository;
    private final CronogramaPagoRepository cronogramaPagoRepository;
    private final CuotaRepository cuotaRepository;

    @Override
    @Transactional
    public CronogramaResponse generarCronograma(Long idCredito) {
        Credito credito = creditoRepository.findById(idCredito)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                CREDITO,
                                idCredito
                        )
                );

        if (cronogramaPagoRepository.existsByCredito(credito)) {
            throw new ReglaNegocioException(
                    "El crédito ya tiene un cronograma generado"
            );
        }

        BigDecimal capital = DecimalUtils.zeroIfNull(
                credito.getMontoAprobado()
        );

        BigDecimal tasa = BigDecimal.valueOf(
                credito.getTasaInteres() == null
                        ? 0.0
                        : credito.getTasaInteres()
        );

        BigDecimal interesTotal =
                calcularInteresTotal(capital, tasa);

        /*
         * Se utiliza la fábrica que ya existía en el proyecto.
         * La fábrica crea el agregado inicial y el servicio completa
         * el cálculo financiero del cronograma.
         */
        CronogramaPago cronograma =
                CreditoFactory.crearCronogramaInicial(credito);

        cronograma.generar(
                credito.getPlazoMeses(),
                LocalDate.now(TimeConfig.ZONA_NEGOCIO)
                        .plusMonths(1),
                capital.add(interesTotal)
        );

        generarDetalleCuotas(
                cronograma,
                capital,
                interesTotal
        );

        /*
         * Verifica el estado resultante mediante el comportamiento
         * propio de la entidad.
         */
        if (!cronograma.estaVigente()) {
            throw new ReglaNegocioException(
                    "El cronograma no pudo quedar vigente"
            );
        }

        CronogramaPago guardado =
                cronogramaPagoRepository.save(cronograma);

        return mapToCronogramaResponse(
                guardado,
                true
        );
    }

    @Override
    @Transactional(readOnly = true)
    public CronogramaResponse obtenerCronogramaPorCredito(
            Long idCredito) {

        Credito credito = creditoRepository.findById(idCredito)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                CREDITO,
                                idCredito
                        )
                );

        return mapToCronogramaResponse(
                obtenerUltimoCronograma(
                        credito,
                        idCredito
                ),
                true
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<CuotaResponse> listarCuotasPorCredito(
            Long idCredito) {

        Credito credito = creditoRepository.findById(idCredito)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                CREDITO,
                                idCredito
                        )
                );

        CronogramaPago cronograma =
                obtenerUltimoCronograma(
                        credito,
                        idCredito
                );

        return cuotaRepository.findByCronogramaPago(cronograma)
                .stream()
                .map(this::mapToCuotaResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CronogramaResponse>
    listarHistorialPorCredito(Long idCredito) {

        Credito credito = creditoRepository
                .findById(idCredito)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                CREDITO,
                                idCredito
                        )
                );

        List<CronogramaPago> cronogramas =
                cronogramaPagoRepository
                        .findByCreditoOrderByIdCronogramaDesc(
                                credito
                        );

        if (cronogramas.isEmpty()) {
            throw new ReglaNegocioException(
                    "No existe historial de cronogramas "
                            + "para el crédito con ID "
                            + idCredito
            );
        }

        Long idActual =
                cronogramas.getFirst()
                        .getIdCronograma();

        return cronogramas.stream()
                .map(cronograma ->
                        mapToCronogramaResponse(
                                cronograma,
                                cronograma.getIdCronograma()
                                        .equals(idActual)
                        )
                )
                .toList();
    }

    private CronogramaPago obtenerUltimoCronograma(
            Credito credito,
            Long idCredito) {

        return cronogramaPagoRepository
                .findTopByCreditoOrderByIdCronogramaDesc(
                        credito
                )
                .orElseThrow(() ->
                        new ReglaNegocioException(
                                "No existe cronograma para "
                                        + "el crédito con ID "
                                        + idCredito
                        )
                );
    }

    private BigDecimal calcularInteresTotal(
            BigDecimal capital,
            BigDecimal tasa) {

        return DecimalUtils.money(
                capital.multiply(tasa)
                        .divide(
                                CIEN,
                                DecimalUtils.MONEY_SCALE,
                                DecimalUtils.MONEY_ROUNDING
                        )
        );
    }

    private void generarDetalleCuotas(
            CronogramaPago cronograma,
            BigDecimal capital,
            BigDecimal interesTotal) {

        int plazo = cronograma.getNumeroCuotas();
        BigDecimal divisor =
                BigDecimal.valueOf(plazo);

        BigDecimal capitalPorCuota = capital.divide(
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

        LocalDate fechaBase =
                cronograma.getFechaPrimerVencimiento();

        for (int numero = 1;
             numero <= plazo;
             numero++) {

            boolean ultimaCuota =
                    numero == plazo;

            BigDecimal capitalCuota = ultimaCuota
                    ? DecimalUtils.money(
                    capital.subtract(
                            capitalAcumulado
                    )
            )
                    : capitalPorCuota;

            BigDecimal interesCuota = ultimaCuota
                    ? DecimalUtils.money(
                    interesTotal.subtract(
                            interesAcumulado
                    )
            )
                    : interesPorCuota;

            Cuota cuota = new Cuota();
            cuota.setNumeroCuota(numero);
            cuota.setFechaVencimiento(
                    fechaBase.plusMonths(
                            (long) numero - 1
                    )
            );
            cuota.setCapitalProgramado(capitalCuota);
            cuota.setInteresProgramado(interesCuota);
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

    private CronogramaResponse mapToCronogramaResponse(
            CronogramaPago cronograma,
            boolean actual) {

        CronogramaResponse response =
                new CronogramaResponse();

        response.setIdCronograma(
                cronograma.getIdCronograma()
        );
        response.setNumeroCuotas(
                cronograma.getNumeroCuotas()
        );
        response.setFechaPrimerVencimiento(
                cronograma.getFechaPrimerVencimiento()
        );
        response.setMontoTotalProgramado(
                DecimalUtils.toDouble(
                        cronograma.getMontoTotalProgramado()
                )
        );
        response.setEstadoCronograma(
                cronograma.getEstadoCronograma().name()
        );
        response.setVigente(
                cronograma.estaVigente()
        );
        response.setReprogramado(
                cronograma.estaReprogramado()
        );
        response.setFinalizado(
                cronograma.estaFinalizado()
        );
        response.setActual(actual);

        return response;
    }

    private CuotaResponse mapToCuotaResponse(
            Cuota cuota) {

        CuotaResponse response =
                new CuotaResponse();

        response.setIdCuota(cuota.getIdCuota());
        response.setNumeroCuota(
                cuota.getNumeroCuota()
        );
        response.setFechaVencimiento(
                cuota.getFechaVencimiento()
        );
        response.setSaldoPendiente(
                DecimalUtils.toDouble(
                        cuota.getSaldoPendiente()
                )
        );
        response.setEstadoCuota(
                cuota.getEstadoCuota().name()
        );
        response.setTotalProgramado(
                cuota.obtenerTotalProgramadoDecimal()
                        .doubleValue()
        );

        return response;
    }
}
