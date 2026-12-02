package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.Test;
import pe.edu.utp.microcreditos.config.TimeConfig;
import pe.edu.utp.microcreditos.model.Analista;
import pe.edu.utp.microcreditos.model.Cliente;
import pe.edu.utp.microcreditos.model.Empleo;
import pe.edu.utp.microcreditos.model.EvaluacionCredito;
import pe.edu.utp.microcreditos.model.HistorialCredito;
import pe.edu.utp.microcreditos.model.Ingreso;
import pe.edu.utp.microcreditos.model.ReglaEvaluacion;
import pe.edu.utp.microcreditos.model.ResultadoEvaluacion;
import pe.edu.utp.microcreditos.model.SolicitudCredito;
import pe.edu.utp.microcreditos.model.enums.CalificacionHistorial;
import pe.edu.utp.microcreditos.model.enums.EstadoRegla;
import pe.edu.utp.microcreditos.util.DecimalUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EvaluacionDominioTest {

    @Test
    void clienteMantieneIngresosYCalculaTotalMonetario() {
        Cliente cliente = new Cliente();
        Ingreso sueldo = ingreso("1500.25");
        Ingreso negocio = ingreso("499.75");
        Ingreso sinMonto = new Ingreso();

        cliente.agregarIngreso(sueldo);
        cliente.agregarIngreso(negocio);
        cliente.agregarIngreso(sinMonto);
        cliente.agregarIngreso(sueldo);

        assertEquals(3, cliente.getIngresos().size());
        assertSame(cliente, sueldo.getCliente());
        assertEquals(
                new BigDecimal("2000.00"),
                cliente.calcularIngresoTotalMensual()
        );
    }

    @Test
    void clienteCalculaIngresoDesdeListaPersistidaSinModificarAgregado() {
        Cliente cliente = new Cliente();

        BigDecimal total = cliente.calcularIngresoTotalMensual(
                List.of(ingreso("1000.10"), ingreso("999.90"))
        );

        assertEquals(new BigDecimal("2000.00"), total);
        assertTrue(cliente.getIngresos().isEmpty());
        assertEquals(
                DecimalUtils.ZERO_MONEY,
                cliente.calcularIngresoTotalMensual(List.of())
        );
        assertEquals(
                DecimalUtils.ZERO_MONEY,
                cliente.calcularIngresoTotalMensual(null)
        );
    }

    @Test
    void clienteNoAceptaIngresoNulo() {
        Cliente cliente = new Cliente();

        assertThrows(
                IllegalArgumentException.class,
                () -> cliente.agregarIngreso(null)
        );
    }

    @Test
    void historialCalculaExposicionTotalConValoresNulos() {
        HistorialCredito historial = new HistorialCredito();
        historial.setDeudaVigente(new BigDecimal("750.25"));
        historial.setDeudaAtrasada(new BigDecimal("49.75"));

        assertEquals(
                new BigDecimal("800.00"),
                historial.calcularDeudaTotal()
        );

        historial.setDeudaAtrasada((BigDecimal) null);

        assertEquals(
                new BigDecimal("750.25"),
                historial.calcularDeudaTotal()
        );
    }

    @Test
    void historialExponeAtrasoRiesgoYVigencia() {
        HistorialCredito historial = new HistorialCredito();
        historial.setDeudaAtrasada(new BigDecimal("10.00"));
        historial.setCalificacion(CalificacionHistorial.DUDOSO);
        historial.setFechaConsulta(LocalDate.now(TimeConfig.ZONA_NEGOCIO).minusMonths(2));

        assertTrue(historial.tieneAtraso());
        assertTrue(historial.esRiesgoAlto());
        assertTrue(historial.consultaReciente(6));

        historial.setCalificacion(CalificacionHistorial.NORMAL);
        historial.setFechaConsulta(LocalDate.now(TimeConfig.ZONA_NEGOCIO).minusMonths(8));

        assertFalse(historial.esRiesgoAlto());
        assertFalse(historial.consultaReciente(6));

        historial.setFechaConsulta(null);
        assertFalse(historial.consultaReciente(6));
    }

    @Test
    void reglaActivaEvaluaTodosLosCriteriosReales() {
        ReglaEvaluacion regla = reglaActiva();

        assertTrue(regla.cumpleTodas(
                new BigDecimal("2000.00"),
                75,
                new BigDecimal("400.00"),
                35
        ));
        assertFalse(regla.cumpleTodas(900.0, 75, 400.0, 35));
        assertFalse(regla.cumpleTodas(2000.0, 59, 400.0, 35));
        assertFalse(regla.cumpleTodas(2000.0, 75, 501.0, 35));
        assertFalse(regla.cumpleTodas(2000.0, 75, 400.0, 71));
    }

    @Test
    void reglaInactivaNoBloqueaEvaluacion() {
        ReglaEvaluacion regla = reglaActiva();
        regla.setEstadoRegla(EstadoRegla.INACTIVA);

        assertTrue(regla.cumpleTodas(
                (BigDecimal) null,
                null,
                (BigDecimal) null,
                null
        ));
    }

    @Test
    void evaluacionValidaInicioCapacidadYPuntaje() {
        EvaluacionCredito evaluacion = new EvaluacionCredito();

        assertThrows(
                IllegalArgumentException.class,
                evaluacion::iniciarEvaluacion
        );

        evaluacion.setSolicitudCredito(new SolicitudCredito());
        assertThrows(
                IllegalArgumentException.class,
                evaluacion::iniciarEvaluacion
        );

        evaluacion.setAnalista(new Analista());
        evaluacion.iniciarEvaluacion();
        assertEquals(LocalDate.now(TimeConfig.ZONA_NEGOCIO), evaluacion.getFechaEvaluacion());

        assertThrows(
                IllegalArgumentException.class,
                evaluacion::calcularCapacidadPago
        );

        evaluacion.setIngresoValidado(new BigDecimal("2000.00"));
        evaluacion.setEgresoEstimado(new BigDecimal("500.00"));
        evaluacion.calcularCapacidadPago();

        assertEquals(
                new BigDecimal("1500.00"),
                evaluacion.getCapacidadPago()
        );
        assertTrue(evaluacion.tieneCapacidadPositiva());

        assertThrows(
                IllegalArgumentException.class,
                () -> evaluacion.asignarPuntaje(101)
        );
        evaluacion.asignarPuntaje(70);
        assertTrue(evaluacion.puntajeAprobatorio(60));
        assertFalse(evaluacion.puntajeAprobatorio(80));
    }

    @Test
    void resultadoValidaAprobacionYConstruyeRechazo() {
        ResultadoEvaluacion resultado = new ResultadoEvaluacion();

        assertThrows(
                IllegalArgumentException.class,
                () -> resultado.aprobar(0.0, 12.0, 12, "Inválido")
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> resultado.aprobar(1000.0, -1.0, 12, "Inválido")
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> resultado.aprobar(1000.0, 12.0, 0, "Inválido")
        );

        resultado.aprobar(1000.0, 12.0, 12, "Cumple reglas");

        assertTrue(resultado.esAprobado());
        assertEquals(new BigDecimal("1000.00"), resultado.getMontoAprobado());

        resultado.rechazar("No cumple capacidad");

        assertFalse(resultado.esAprobado());
        assertEquals(DecimalUtils.ZERO_MONEY, resultado.getMontoAprobado());
        assertEquals(0, resultado.getPlazoAprobadoMeses());
    }

    @Test
    void empleoActualizaDatosYValidaAntiguedad() {
        Empleo empleo = new Empleo();

        empleo.actualizarEmpleo(
                "Empresa SAC",
                "Analista",
                "INDEFINIDO",
                18,
                2500.0
        );

        assertEquals("Empresa SAC", empleo.getEmpresa());
        assertTrue(empleo.cumpleAntiguedadMinima(6));
        assertFalse(empleo.cumpleAntiguedadMinima(24));
        assertFalse(empleo.cumpleAntiguedadMinima(null));

        assertThrows(
                IllegalArgumentException.class,
                () -> empleo.actualizarEmpleo(
                        "",
                        "Analista",
                        "INDEFINIDO",
                        18,
                        2500.0
                )
        );
    }

    private Ingreso ingreso(String monto) {
        Ingreso ingreso = new Ingreso();
        ingreso.setMontoMensual(new BigDecimal(monto));
        return ingreso;
    }

    private ReglaEvaluacion reglaActiva() {
        ReglaEvaluacion regla = new ReglaEvaluacion();
        regla.setEstadoRegla(EstadoRegla.ACTIVA);
        regla.setIngresoMinimo(new BigDecimal("1000.00"));
        regla.setPuntajeMinimo(60);
        regla.setDeudaMaximaPermitida(new BigDecimal("500.00"));
        regla.setEdadMinima(18);
        regla.setEdadMaxima(70);
        return regla;
    }
}
