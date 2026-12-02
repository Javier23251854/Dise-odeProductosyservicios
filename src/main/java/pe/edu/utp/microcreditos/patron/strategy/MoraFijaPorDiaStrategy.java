package pe.edu.utp.microcreditos.patron.strategy;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import pe.edu.utp.microcreditos.config.ParametrosNegocio;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;

@Component
public class MoraFijaPorDiaStrategy implements EstrategiaCalculoMora {

    private final ParametrosNegocio parametrosNegocio;

    @Autowired
    public MoraFijaPorDiaStrategy(ParametrosNegocio parametrosNegocio) {
        this.parametrosNegocio = parametrosNegocio;
    }

    @Override
    public BigDecimal calcular(BigDecimal saldoPendiente, long diasAtraso) {
        if (diasAtraso <= 0) {
            return DecimalUtils.ZERO_MONEY;
        }
        BigDecimal factor = BigDecimal.valueOf(parametrosNegocio.getFactorMoraPorDia());
        return DecimalUtils.money(factor.multiply(BigDecimal.valueOf(diasAtraso)));
    }
}
