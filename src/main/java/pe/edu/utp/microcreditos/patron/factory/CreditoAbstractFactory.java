package pe.edu.utp.microcreditos.patron.factory;

import  pe.edu.utp.microcreditos.model.Credito;
import pe.edu.utp.microcreditos.model.CronogramaPago;
import pe.edu.utp.microcreditos.model.ResultadoEvaluacion;

/**
 * Interfaz para el patrón Factory Method.
 * Define los métodos para crear objetos Credito y CronogramaPago
 * a partir de un ResultadoEvaluacion.
 * Aplica el principio Open/Closed: permite nuevas fábricas sin modificar código existente.
 */
public interface CreditoAbstractFactory {

    /**
     * Crea un objeto Credito a partir del resultado de una evaluación aprobada.
     *
     * @param resultado resultado de la evaluación con monto, tasa y plazo aprobados
     * @param numeroCredito código único para el crédito
     * @return Credito listo para persistir
     */
    Credito crearCredito(ResultadoEvaluacion resultado, String numeroCredito);

    /**
     * Crea un CronogramaPago inicial para un crédito recién aprobado.
     *
     * @param credito crédito aprobado
     * @return CronogramaPago listo para persistir
     */
    CronogramaPago crearCronograma(Credito credito);
}