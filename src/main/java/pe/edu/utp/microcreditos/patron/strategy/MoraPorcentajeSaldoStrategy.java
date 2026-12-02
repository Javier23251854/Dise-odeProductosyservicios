package pe.edu.utp.microcreditos.patron.strategy;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import pe.edu.utp.microcreditos.config.ParametrosNegocio;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;

@Component
public class MoraPorcentajeSaldoStrategy implements EstrategiaCalculoMora {

    private final ParametrosNegocio parametrosNegocio;

    @Autowired
    public MoraPorcentajeSaldoStrategy(ParametrosNegocio parametrosNegocio) {
        this.parametrosNegocio = parametrosNegocio;
    }

    @Override
    public BigDecimal calcular(BigDecimal saldoPendiente, long diasAtraso) {
        if (saldoPendiente == null
                || saldoPendiente.compareTo(BigDecimal.ZERO) <= 0
                || diasAtraso <= 0) {
            return DecimalUtils.ZERO_MONEY;
        }

        BigDecimal porcentaje = BigDecimal.valueOf(parametrosNegocio.getPorcentajeMoraSaldo());
        return DecimalUtils.money(
                saldoPendiente
                        .multiply(porcentaje)
                        .multiply(BigDecimal.valueOf(diasAtraso))
        );
    }
}
