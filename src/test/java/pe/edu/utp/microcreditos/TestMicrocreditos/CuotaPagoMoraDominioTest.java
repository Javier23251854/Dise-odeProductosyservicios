package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.Test;
import pe.edu.utp.microcreditos.config.TimeConfig;
import pe.edu.utp.microcreditos.model.Cuota;
import pe.edu.utp.microcreditos.model.Mora;
import pe.edu.utp.microcreditos.model.NotificacionCobranza;
import pe.edu.utp.microcreditos.model.Pago;
import pe.edu.utp.microcreditos.model.enums.EstadoCuota;
import pe.edu.utp.microcreditos.model.enums.EstadoMora;
import pe.edu.utp.microcreditos.model.enums.TipoNotificacion;
import pe.edu.utp.microcreditos.patron.strategy.EstrategiaCalculoMora;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CuotaPagoMoraDominioTest {

    @Test
    void cuotaDistribuyePagoEnMoraInteresYCapital() {
        Cuota cuota = crearCuota(
                1000.0,
                100.0,
                50.0,
                0.0
        );

        cuota.registrarPago(50.0);

        assertEquals(
                0,
                bd("0.00").compareTo(
                        cuota.obtenerMoraPendienteDecimal()
                )
        );
        assertEquals(
                0,
                bd("100.00").compareTo(
                        cuota.obtenerInteresPendienteDecimal()
                )
        );
        assertEquals(
                0,
                bd("1000.00").compareTo(
                        cuota.obtenerCapitalPendienteDecimal()
                )
        );

        cuota.registrarPago(100.0);

        assertEquals(
                0,
                bd("0.00").compareTo(
                        cuota.obtenerInteresPendienteDecimal()
                )
        );
        assertEquals(
                0,
                bd("1000.00").compareTo(
                        cuota.obtenerCapitalPendienteDecimal()
                )
        );

        cuota.registrarPago(400.0);

        assertEquals(
                0,
                bd("600.00").compareTo(
                        cuota.obtenerCapitalPendienteDecimal()
                )
        );
        assertTrue(cuota.estaPagoParcial());
    }

    @Test
    void cuotaCompletaCambiaAPagada() {
        Cuota cuota = crearCuota(
                1000.0,
                100.0,
                0.0,
                0.0
        );

        cuota.registrarPago(1100.0);

        assertTrue(cuota.estaPagada());
        assertFalse(cuota.tieneSaldoPendiente());
    }

    @Test
    void cuotaReprogramadaNoAceptaPago() {
        Cuota cuota = crearCuota(
                1000.0,
                100.0,
                0.0,
                0.0
        );

        cuota.marcarReprogramada();

        assertTrue(cuota.estaReprogramada());

        assertThrows(
                IllegalArgumentException.class,
                () -> cuota.registrarPago(100.0)
        );
    }

    @Test
    void cuotaMarcaVencidaSoloCuandoCorresponde() {
        LocalDate hoy =
                LocalDate.now(TimeConfig.ZONA_NEGOCIO);

        Cuota vencida = crearCuota(
                1000.0,
                100.0,
                0.0,
                0.0
        );

        vencida.setFechaVencimiento(
                hoy.minusDays(1)
        );
        vencida.marcarVencidaSiCorresponde(hoy);

        assertEquals(
                EstadoCuota.VENCIDA,
                vencida.getEstadoCuota()
        );

        Cuota futura = crearCuota(
                1000.0,
                100.0,
                0.0,
                0.0
        );

        futura.setFechaVencimiento(
                hoy.plusDays(1)
        );
        futura.marcarVencidaSiCorresponde(hoy);

        assertEquals(
                EstadoCuota.PENDIENTE,
                futura.getEstadoCuota()
        );
    }

    @Test
    void moraUsaEstrategiaYCierraEstados() {
        LocalDate hoy =
                LocalDate.now(TimeConfig.ZONA_NEGOCIO);

        Cuota cuota = crearCuota(
                1000.0,
                100.0,
                0.0,
                0.0
        );

        cuota.setFechaVencimiento(
                hoy.minusDays(10)
        );

        EstrategiaCalculoMora estrategia =
                (saldo, dias) ->
                        BigDecimal.valueOf(
                                dias * 2L
                        );

        Mora mora = new Mora();
        mora.setCuota(cuota);
        mora.setEstrategiaCalculoMora(
                estrategia
        );
        mora.calcularMora(hoy);

        assertTrue(mora.estaGenerada());
        assertEquals(10, mora.getDiasAtraso());
        assertEquals(
                0,
                bd("20.00").compareTo(
                        mora.getMontoMora()
                )
        );

        mora.marcarPagada();

        assertTrue(mora.estaPagada());
        assertTrue(mora.estaCerrada());
        assertEquals(
                EstadoMora.PAGADA,
                mora.getEstadoMora()
        );
    }

    @Test
    void moraPuedeCondonarse() {
        Mora mora = new Mora();
        mora.setEstadoMora(
                EstadoMora.GENERADA
        );

        mora.condonar();

        assertTrue(mora.estaCondonada());
        assertTrue(mora.estaCerrada());
    }

    @Test
    void pagoValidaDatosObligatorios() {
        Pago pago = new Pago();

        assertThrows(
                IllegalArgumentException.class,
                pago::aplicarPago
        );

        Cuota cuota = crearCuota(
                1000.0,
                100.0,
                0.0,
                0.0
        );

        pago.setCuota(cuota);
        pago.setMontoPagado(0.0);

        assertThrows(
                IllegalArgumentException.class,
                pago::aplicarPago
        );

        pago.setMontoPagado(100.0);
        pago.setMedioPago(" ");

        assertThrows(
                IllegalArgumentException.class,
                pago::aplicarPago
        );

        pago.setMedioPago("EFECTIVO");
        pago.setNumeroOperacion(" ");

        assertThrows(
                IllegalArgumentException.class,
                pago::aplicarPago
        );
    }

    @Test
    void tipoNotificacionNormalizaAlias() {
        assertEquals(
                TipoNotificacion.AVISO_MORA,
                TipoNotificacion.AVISOMORA
                        .normalizar()
        );

        assertTrue(
                TipoNotificacion.AVISOMORA
                        .esCobranza()
        );

        assertFalse(
                TipoNotificacion.RECORDATORIO
                        .esCobranza()
        );
    }

    @Test
    void notificacionValidaDatos() {
        NotificacionCobranza notificacion =
                new NotificacionCobranza();

        assertThrows(
                IllegalArgumentException.class,
                notificacion::marcarEnviada
        );
    }

    private Cuota crearCuota(
            double capital,
            double interes,
            double mora,
            double pagado) {

        Cuota cuota = new Cuota();
        cuota.setNumeroCuota(1);
        cuota.setFechaVencimiento(
                LocalDate.now(
                        TimeConfig.ZONA_NEGOCIO
                ).plusDays(10)
        );
        cuota.setCapitalProgramado(capital);
        cuota.setInteresProgramado(interes);
        cuota.setMoraGenerada(mora);
        cuota.setMontoPagado(pagado);
        cuota.inicializar();

        return cuota;
    }

    private BigDecimal bd(String value) {
        return new BigDecimal(value);
    }
}
