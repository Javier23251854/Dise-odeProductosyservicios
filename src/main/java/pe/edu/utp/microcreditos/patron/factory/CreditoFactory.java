package pe.edu.utp.microcreditos.patron.factory;

import pe.edu.utp.microcreditos.config.TimeConfig;

import pe.edu.utp.microcreditos.model.Credito;
import pe.edu.utp.microcreditos.model.CronogramaPago;
import pe.edu.utp.microcreditos.model.ResultadoEvaluacion;
import pe.edu.utp.microcreditos.model.enums.EstadoCredito;
import pe.edu.utp.microcreditos.model.enums.EstadoCronograma;

import java.time.LocalDate;

/**
 * Implementación de CreditoAbstractFactory.
 * Aplica los patrones Singleton y Factory Method.
 * Singleton: instancia única mediante constructor privado y getInstance().
 * Factory Method: implementa los métodos de creación.
 * Principios SOLID:
 * - SRP: solo se encarga de crear objetos.
 * - OCP: permite nuevas fábricas extendiendo la interfaz.
 * - DIP: los servicios dependen de la abstracción.
 */
public class CreditoFactory implements CreditoAbstractFactory {

    // ============================================================
    //  SINGLETON
    // ============================================================

    private static final CreditoFactory INSTANCE = new CreditoFactory();

    private CreditoFactory() {
        // Constructor privado
    }

    public static CreditoFactory getInstance() {
        return INSTANCE;
    }

    // ============================================================
    //  FACTORY METHOD
    // ============================================================

    @Override
    public Credito crearCredito(ResultadoEvaluacion resultado, String numeroCredito) {
        if (resultado == null) {
            throw new IllegalArgumentException("El resultado de evaluación es obligatorio");
        }
        if (numeroCredito == null || numeroCredito.isBlank()) {
            throw new IllegalArgumentException("El número de crédito es obligatorio");
        }

        Credito credito = new Credito();
        credito.setNumeroCredito(numeroCredito);
        credito.setFechaAprobacion(LocalDate.now(TimeConfig.ZONA_NEGOCIO));
        credito.setMontoAprobado(resultado.getMontoAprobado());
        credito.setTasaInteres(resultado.getTasaInteresAprobada());
        credito.setPlazoMeses(resultado.getPlazoAprobadoMeses());
        credito.setEstadoCredito(EstadoCredito.APROBADO);
        credito.setSaldoCapital(resultado.getMontoAprobado());
        credito.setSolicitudCredito(resultado.getEvaluacionCredito().getSolicitudCredito());

        return credito;
    }

    @Override
    public CronogramaPago crearCronograma(Credito credito) {
        if (credito == null) {
            throw new IllegalArgumentException("El crédito es obligatorio para crear el cronograma");
        }

        CronogramaPago cronograma = new CronogramaPago();
        cronograma.setCredito(credito);
        cronograma.setFechaGeneracion(LocalDate.now(TimeConfig.ZONA_NEGOCIO));
        cronograma.setNumeroCuotas(credito.getPlazoMeses());
        cronograma.setFechaPrimerVencimiento(LocalDate.now(TimeConfig.ZONA_NEGOCIO).plusMonths(1));
        cronograma.setMontoTotalProgramado(credito.getMontoAprobado());
        cronograma.setEstadoCronograma(EstadoCronograma.GENERADO);

        return cronograma;
    }

    // ============================================================
    //  MÉTODOS ESTÁTICOS DE CONVENIENCIA
    // ============================================================

    public static Credito crearDesdeResultado(ResultadoEvaluacion resultado, String numeroCredito) {
        return getInstance().crearCredito(resultado, numeroCredito);
    }

    public static CronogramaPago crearCronogramaInicial(Credito credito) {
        return getInstance().crearCronograma(credito);
    }
}