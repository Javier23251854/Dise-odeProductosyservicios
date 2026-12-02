package pe.edu.utp.microcreditos.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Utilidades centralizadas para trabajar con importes monetarios.
 */
public final class DecimalUtils {

    public static final int MONEY_SCALE = 2;
    public static final RoundingMode MONEY_ROUNDING = RoundingMode.HALF_UP;
    public static final BigDecimal ZERO_MONEY = BigDecimal.ZERO.setScale(MONEY_SCALE, MONEY_ROUNDING);

    private DecimalUtils() {
    }

    public static BigDecimal fromDouble(Double value) {
        return value == null ? null : BigDecimal.valueOf(value);
    }

    public static BigDecimal money(Double value) {
        return money(fromDouble(value));
    }

    public static BigDecimal money(BigDecimal value) {
        return value == null ? null : value.setScale(MONEY_SCALE, MONEY_ROUNDING);
    }

    public static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? ZERO_MONEY : value;
    }

    public static Double toDouble(BigDecimal value) {
        return value == null ? null : value.doubleValue();
    }

    public static boolean isPositive(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) > 0;
    }

    public static boolean isNegative(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) < 0;
    }

    public static boolean isZero(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) == 0;
    }
}
