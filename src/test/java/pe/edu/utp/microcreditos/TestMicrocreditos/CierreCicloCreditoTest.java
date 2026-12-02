package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.Test;
import pe.edu.utp.microcreditos.model.Credito;
import pe.edu.utp.microcreditos.model.CronogramaPago;
import pe.edu.utp.microcreditos.model.Cuota;
import pe.edu.utp.microcreditos.model.HistorialCredito;
import pe.edu.utp.microcreditos.model.Mora;
import pe.edu.utp.microcreditos.model.Reprogramacion;
import pe.edu.utp.microcreditos.model.enums.CalificacionHistorial;
import pe.edu.utp.microcreditos.model.enums.EstadoCredito;
import pe.edu.utp.microcreditos.model.enums.EstadoCronograma;
import pe.edu.utp.microcreditos.model.enums.EstadoCuota;
import pe.edu.utp.microcreditos.model.enums.EstadoMora;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Month;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CierreCicloCreditoTest {

    @Test
    void creditoReprogramadoSeCancelaAlQuedarSinSaldo() {
        Credito credito = new Credito();
        credito.setEstadoCredito(
                EstadoCredito.REPROGRAMADO
        );
        credito.setSaldoCapital(100.0);

        credito.actualizarSaldo(
                BigDecimal.ZERO
        );

        assertTrue(credito.estaCancelado());
    }

    @Test
    void creditoActivoPuedeReprogramarse() {
        Credito credito = new Credito();
        credito.setEstadoCredito(
                EstadoCredito.DESEMBOLSADO
        );
        credito.setSaldoCapital(1000.0);

        credito.reprogramar(18);

        assertTrue(credito.estaReprogramado());
        assertTrue(credito.estaActivo());
        assertEquals(18, credito.getPlazoMeses());
    }

    @Test
    void creditoAprobadoNoPuedeReprogramarse() {
        Credito credito = new Credito();
        credito.setEstadoCredito(
                EstadoCredito.APROBADO
        );
        credito.setSaldoCapital(1000.0);

        assertThrows(
                IllegalStateException.class,
                () -> credito.reprogramar(18)
        );
    }

    @Test
    void cronogramaFinalizaSoloConTodasLasCuotasPagadas() {
        CronogramaPago cronograma =
                new CronogramaPago();

        cronograma.setEstadoCronograma(
                EstadoCronograma.GENERADO
        );

        Cuota pagada = new Cuota();
        pagada.setEstadoCuota(
                EstadoCuota.PAGADA
        );

        Cuota pendiente = new Cuota();
        pendiente.setEstadoCuota(
                EstadoCuota.PENDIENTE
        );

        cronograma.setCuotas(
                List.of(pagada, pendiente)
        );

        assertFalse(
                cronograma.finalizarSiCorresponde()
        );
        assertFalse(cronograma.estaFinalizado());

        pendiente.setEstadoCuota(
                EstadoCuota.PAGADA
        );

        assertTrue(
                cronograma.finalizarSiCorresponde()
        );
        assertTrue(cronograma.estaFinalizado());
    }

    @Test
    void moraReprogramadaQuedaCerrada() {
        Mora mora = new Mora();
        mora.setEstadoMora(
                EstadoMora.GENERADA
        );

        mora.marcarReprogramada();

        assertTrue(mora.estaReprogramada());
        assertTrue(mora.estaCerrada());
    }

    @Test
    void historialRegistraConsultaYValidaVigencia() {
        pe.edu.utp.microcreditos.model.Cliente cliente =
                new pe.edu.utp.microcreditos.model.Cliente();

        HistorialCredito historial =
                new HistorialCredito();

        historial.registrarConsulta(
                cliente,
                "Central de Riesgos",
                CalificacionHistorial.NORMAL,
                new BigDecimal("500.00"),
                new BigDecimal("25.00")
        );

        assertEquals(
                new BigDecimal("525.00"),
                historial.calcularDeudaTotal()
        );
        assertTrue(historial.tieneAtraso());
        assertTrue(historial.consultaReciente(6));
        assertTrue(historial.esAptoParaEvaluacion());
    }

    @Test
    void historialFuturoNoSeConsideraReciente() {
        HistorialCredito historial =
                new HistorialCredito();

        historial.setFechaConsulta(
                LocalDate.of(
                        2026,
                        Month.AUGUST,
                        1
                )
        );

        assertFalse(
                historial.consultaReciente(
                        6,
                        LocalDate.of(
                                2026,
                                Month.JULY,
                                14
                        )
                )
        );
    }

    @Test
    void reprogramacionExponeSusEstados() {
        Reprogramacion reprogramacion =
                new Reprogramacion();

        reprogramacion.setEstadoReprogramacion(
                pe.edu.utp.microcreditos.model.enums
                        .EstadoReprogramacion.PENDIENTE
        );

        assertTrue(reprogramacion.estaPendiente());

        reprogramacion.aprobar();

        assertTrue(reprogramacion.estaAprobada());
        assertFalse(reprogramacion.estaRechazada());
    }
}

