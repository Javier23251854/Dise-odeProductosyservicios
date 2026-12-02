package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.Test;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DecimalUtilsTest {

    @Test
    void conversionesManejanNulosYRedondeo() {
        assertNull(DecimalUtils.fromDouble(null));
        assertNull(DecimalUtils.money((Double) null));
        assertNull(DecimalUtils.money((BigDecimal) null));
        assertNull(DecimalUtils.toDouble(null));

        assertEquals(
                new BigDecimal("10.13"),
                DecimalUtils.money(
                        new BigDecimal("10.125")
                )
        );

        assertEquals(
                new BigDecimal("5.50"),
                DecimalUtils.money(5.5)
        );

        assertEquals(
                BigDecimal.valueOf(3.25),
                DecimalUtils.fromDouble(3.25)
        );

        assertEquals(
                7.5,
                DecimalUtils.toDouble(
                        new BigDecimal("7.50")
                )
        );
    }

    @Test
    void ceroSiNuloConservaValorExistente() {
        assertEquals(
                DecimalUtils.ZERO_MONEY,
                DecimalUtils.zeroIfNull(null)
        );

        BigDecimal valor =
                new BigDecimal("8.75");

        assertEquals(
                valor,
                DecimalUtils.zeroIfNull(valor)
        );
    }

    @Test
    void signosReconocenNulosPositivosNegativosYCero() {
        assertFalse(DecimalUtils.isPositive(null));
        assertFalse(DecimalUtils.isNegative(null));
        assertFalse(DecimalUtils.isZero(null));

        assertTrue(
                DecimalUtils.isPositive(
                        BigDecimal.ONE
                )
        );
        assertFalse(
                DecimalUtils.isPositive(
                        BigDecimal.ZERO
                )
        );

        assertTrue(
                DecimalUtils.isNegative(
                        BigDecimal.ONE.negate()
                )
        );
        assertFalse(
                DecimalUtils.isNegative(
                        BigDecimal.ZERO
                )
        );

        assertTrue(
                DecimalUtils.isZero(
                        BigDecimal.ZERO
                )
        );
        assertFalse(
                DecimalUtils.isZero(
                        BigDecimal.ONE
                )
        );
    }
}
