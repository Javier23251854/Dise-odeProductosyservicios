package pe.edu.utp.microcreditos.patron.strategy;

import java.math.BigDecimal;

/** Estrategia para calcular mora con precisión decimal. */
public interface EstrategiaCalculoMora {

    BigDecimal calcular(BigDecimal saldoPendiente, long diasAtraso);
}
