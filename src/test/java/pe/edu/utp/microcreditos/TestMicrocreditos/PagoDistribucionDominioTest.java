package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.Test;
import pe.edu.utp.microcreditos.model.Pago;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PagoDistribucionDominioTest {

    @Test
    void registrarDistribucion_conservaTrazabilidad() {
        Pago pago = new Pago();
        pago.setMontoPagado(550.0);

        BigDecimal mora = new BigDecimal("50.00");
        BigDecimal interes = new BigDecimal("100.00");
        BigDecimal capital = new BigDecimal("400.00");

        pago.registrarDistribucion(
                mora,
                interes,
                capital
        );

        assertEquals(
                mora,
                pago.getMontoAplicadoMora()
        );
        assertEquals(
                interes,
                pago.getMontoAplicadoInteres()
        );
        assertEquals(
                capital,
                pago.getMontoAplicadoCapital()
        );
    }

    @Test
    void registrarDistribucion_rechazaSumaDistintaAlPago() {
        Pago pago = new Pago();
        pago.setMontoPagado(500.0);

        BigDecimal mora = BigDecimal.ZERO;
        BigDecimal interes = new BigDecimal("100.00");
        BigDecimal capital = new BigDecimal("399.99");

        assertThrows(
                IllegalArgumentException.class,
                () -> pago.registrarDistribucion(
                        mora,
                        interes,
                        capital
                )
        );
    }

    @Test
    void registrarDistribucion_rechazaComponentesNegativos() {
        Pago pago = new Pago();
        pago.setMontoPagado(100.0);

        BigDecimal mora = new BigDecimal("-1.00");
        BigDecimal interes = new BigDecimal("1.00");
        BigDecimal capital = new BigDecimal("100.00");

        assertThrows(
                IllegalArgumentException.class,
                () -> pago.registrarDistribucion(
                        mora,
                        interes,
                        capital
                )
        );
    }

    @Test
    void registrarDistribucion_rechazaComponenteNulo() {
        Pago pago = new Pago();
        pago.setMontoPagado(100.0);

        BigDecimal mora = BigDecimal.ZERO;
        BigDecimal interes = null;
        BigDecimal capital = new BigDecimal("100.00");

        assertThrows(
                IllegalArgumentException.class,
                () -> pago.registrarDistribucion(
                        mora,
                        interes,
                        capital
                )
        );
    }

    @Test
    void registrarDistribucion_rechazaPagoSinMontoRecibido() {
        Pago pago = new Pago();

        BigDecimal mora = BigDecimal.ZERO;
        BigDecimal interes = BigDecimal.ZERO;
        BigDecimal capital = BigDecimal.ZERO;

        assertThrows(
                IllegalArgumentException.class,
                () -> pago.registrarDistribucion(
                        mora,
                        interes,
                        capital
                )
        );
    }
}
