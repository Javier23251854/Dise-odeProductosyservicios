package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.Test;
import pe.edu.utp.microcreditos.model.Cuota;
import pe.edu.utp.microcreditos.model.enums.EstadoCuota;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PrecisionMonetariaTest {

    @Test
    void cuotaMantienePrecisionDecimalExacta() {
        Cuota cuota = new Cuota();
        cuota.setNumeroCuota(1);
        cuota.setFechaVencimiento(LocalDate.now().plusMonths(1));
        cuota.setCapitalProgramado(new BigDecimal("0.10"));
        cuota.setInteresProgramado(new BigDecimal("0.20"));
        cuota.setMoraGenerada(BigDecimal.ZERO);
        cuota.setMontoPagado(BigDecimal.ZERO);

        cuota.inicializar();

        assertEquals(0, new BigDecimal("0.30").compareTo(cuota.getSaldoPendiente()));

        cuota.registrarPago(new BigDecimal("0.30"));

        assertEquals(0, BigDecimal.ZERO.compareTo(cuota.getSaldoPendiente()));
        assertEquals(EstadoCuota.PAGADA, cuota.getEstadoCuota());
    }
}
