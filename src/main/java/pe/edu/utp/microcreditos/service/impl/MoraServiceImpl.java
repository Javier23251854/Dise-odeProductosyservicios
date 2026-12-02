package pe.edu.utp.microcreditos.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.config.ParametrosNegocio;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;
import pe.edu.utp.microcreditos.model.Cuota;
import pe.edu.utp.microcreditos.model.Mora;
import pe.edu.utp.microcreditos.model.enums.EstadoCuota;
import pe.edu.utp.microcreditos.record.MoraResponse;
import pe.edu.utp.microcreditos.repository.CuotaRepository;
import pe.edu.utp.microcreditos.repository.MoraRepository;
import pe.edu.utp.microcreditos.service.MoraService;
import pe.edu.utp.microcreditos.patron.strategy.EstrategiaCalculoMora;
import pe.edu.utp.microcreditos.patron.strategy.MoraFijaPorDiaStrategy;
import pe.edu.utp.microcreditos.patron.strategy.MoraPorcentajeSaldoStrategy;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class MoraServiceImpl implements MoraService {

    private static final List<EstadoCuota> ESTADOS_PROCESABLES = List.of(
            EstadoCuota.PENDIENTE,
            EstadoCuota.VENCIDA,
            EstadoCuota.PAGO_PARCIAL
    );

    private final MoraRepository moraRepository;
    private final CuotaRepository cuotaRepository;
    private final MoraFijaPorDiaStrategy estrategiaFija;
    private final MoraPorcentajeSaldoStrategy estrategiaPorcentual;
    private final ParametrosNegocio parametrosNegocio;
    private final Clock clock;

    @Override
    @Transactional
    public MoraResponse calcularMoraDeCuota(Long idCuota) {
        Cuota cuota = cuotaRepository.findById(idCuota)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                "Cuota",
                                idCuota
                        )
                );

        LocalDate fechaProceso = LocalDate.now(clock);

        if (!cuota.estaVencida(fechaProceso)) {
            throw new ReglaNegocioException(
                    "La cuota no está vencida, no corresponde generar mora"
            );
        }

        Mora mora = moraRepository.findByCuota(cuota)
                .orElseGet(Mora::new);

        validarMoraProcesable(mora);

        Mora moraGuardada = procesarMora(
                cuota,
                mora,
                fechaProceso,
                seleccionarEstrategia()
        );

        return mapToResponse(moraGuardada);
    }

    @Override
    @Transactional
    public MoraResponse condonarMora(Long idMora) {
        if (idMora == null) {
            throw new ReglaNegocioException(
                    "El identificador de la mora es obligatorio"
            );
        }

        Mora mora = moraRepository.findById(idMora)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                "Mora",
                                idMora
                        )
                );

        if (!mora.estaGenerada()) {
            throw new ReglaNegocioException(
                    "Solo se puede condonar una mora generada"
            );
        }

        Cuota cuota = mora.getCuota();

        if (cuota == null) {
            throw new ReglaNegocioException(
                    "La mora no está asociada a una cuota"
            );
        }

        if (DecimalUtils.zeroIfNull(cuota.getMontoPagado())
                .compareTo(java.math.BigDecimal.ZERO) > 0) {
            throw new ReglaNegocioException(
                    "No se puede condonar una mora después "
                            + "de registrar pagos en la cuota"
            );
        }

        mora.condonar();

        cuota.setMoraGenerada(DecimalUtils.ZERO_MONEY);
        cuota.calcularSaldoPendiente();

        cuotaRepository.save(cuota);

        return mapToResponse(
                moraRepository.save(mora)
        );
    }

    @Override
    @Transactional
    public void actualizarMoraDeCuotasVencidas() {
        LocalDate fechaProceso = LocalDate.now(clock);

        List<Cuota> cuotasVencidas = cuotaRepository
                .findByFechaVencimientoBeforeAndEstadoCuotaIn(
                        fechaProceso,
                        ESTADOS_PROCESABLES
                );

        EstrategiaCalculoMora estrategia = seleccionarEstrategia();

        for (Cuota cuota : cuotasVencidas) {
            Mora mora = moraRepository.findByCuota(cuota)
                    .orElseGet(Mora::new);

            /*
             * Una mora pagada o condonada es un registro cerrado.
             * No debe reabrirse automáticamente porque eso volvería
             * a cobrar un importe que ya fue cancelado o condonado.
             */
            if (mora.estaCerrada()) {
                log.debug(
                        "Se omite la cuota {} porque su mora está cerrada con estado {}",
                        cuota.getIdCuota(),
                        mora.getEstadoMora()
                );
                continue;
            }

            procesarMora(
                    cuota,
                    mora,
                    fechaProceso,
                    estrategia
            );
        }
    }

    private Mora procesarMora(
            Cuota cuota,
            Mora mora,
            LocalDate fechaProceso,
            EstrategiaCalculoMora estrategia) {

        mora.setCuota(cuota);
        mora.setEstrategiaCalculoMora(estrategia);

        /*
         * Se retira temporalmente la mora anterior antes de recalcular.
         * Así la estrategia porcentual trabaja sobre la deuda real
         * pendiente y no genera mora sobre otra mora.
         */
        cuota.setMoraGenerada(DecimalUtils.ZERO_MONEY);
        cuota.calcularSaldoPendiente();

        mora.calcularMora(fechaProceso);

        cuota.setMoraGenerada(mora.getMontoMora());
        cuota.calcularSaldoPendiente();
        cuota.marcarVencidaSiCorresponde(fechaProceso);

        cuotaRepository.save(cuota);

        return moraRepository.save(mora);
    }

    private void validarMoraProcesable(Mora mora) {
        if (mora.estaCerrada()) {
            throw new ReglaNegocioException(
                    "La mora de la cuota ya se encuentra cerrada con estado "
                            + mora.getEstadoMora()
            );
        }
    }

    private EstrategiaCalculoMora seleccionarEstrategia() {
        return parametrosNegocio
                .isUsarEstrategiaPorcentual()
                ? estrategiaPorcentual
                : estrategiaFija;
    }

    private MoraResponse mapToResponse(Mora mora) {
        MoraResponse response = new MoraResponse();

        response.setIdMora(mora.getIdMora());
        response.setMontoMora(DecimalUtils.toDouble(mora.getMontoMora()));
        response.setDiasAtraso(mora.getDiasAtraso());
        response.setFechaCalculo(mora.getFechaCalculo());

        if (mora.getEstadoMora() != null) {
            response.setEstadoMora(
                    mora.getEstadoMora().name()
            );
        }

        if (mora.getCuota() != null) {
            response.setIdCuota(
                    mora.getCuota().getIdCuota()
            );

            response.setNumeroCuota(
                    mora.getCuota().getNumeroCuota()
            );

            response.setSaldoPendienteCuota(
                    DecimalUtils.toDouble(mora.getCuota().getSaldoPendiente())
            );

            response.setEstadoCuota(
                    mora.getCuota().getEstadoCuota().name()
            );
        }

        return response;
    }
}
