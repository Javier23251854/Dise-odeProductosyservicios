package pe.edu.utp.microcreditos.patron.singleton;

/**
 * Singleton clásico encargado de normalizar los datos textuales
 * relacionados con una operación de pago.
 *
 * <p>La clase no mantiene estado mutable, por lo que su instancia
 * puede compartirse de forma segura entre diferentes operaciones.</p>
 *
 * <p>Se utiliza el patrón Initialization-on-demand holder, que
 * proporciona inicialización diferida y seguridad entre hilos sin
 * necesidad de sincronización manual.</p>
 */
@SuppressWarnings("java:S6548")
public final class NormalizadorOperacionSingleton {

    /**
     * Constructor privado para impedir la creación de instancias
     * desde otras clases.
     */
    private NormalizadorOperacionSingleton() {
    }

    /**
     * Clase interna encargada de almacenar la única instancia.
     * La instancia se crea solamente cuando se ejecuta por primera
     * vez el método getInstance().
     */
    private static final class Holder {

        private static final NormalizadorOperacionSingleton INSTANCE =
                new NormalizadorOperacionSingleton();

        private Holder() {
        }
    }

    /**
     * Devuelve siempre la única instancia del normalizador.
     *
     * @return instancia única de NormalizadorOperacionSingleton
     */
    public static NormalizadorOperacionSingleton getInstance() {
        return Holder.INSTANCE;
    }

    /**
     * Normaliza un número de operación eliminando los espacios
     * ubicados al inicio y al final.
     *
     * @param numeroOperacion número de operación recibido
     * @return número de operación normalizado
     * @throws IllegalArgumentException cuando el valor es nulo
     */
    public String normalizarNumeroOperacion(
            String numeroOperacion) {

        return normalizar(numeroOperacion);
    }

    /**
     * Normaliza el medio de pago eliminando los espacios ubicados
     * al inicio y al final.
     *
     * @param medioPago medio de pago recibido
     * @return medio de pago normalizado
     * @throws IllegalArgumentException cuando el valor es nulo
     */
    public String normalizarMedioPago(String medioPago) {
        return normalizar(medioPago);
    }

    /**
     * Aplica la normalización común a los valores recibidos.
     *
     * @param valor texto que será normalizado
     * @return texto sin espacios externos
     * @throws IllegalArgumentException cuando el valor es nulo
     */
    private String normalizar(String valor) {
        if (valor == null) {
            throw new IllegalArgumentException(
                    "El valor que se desea normalizar "
                            + "no puede ser nulo"
            );
        }

        return valor.trim();
    }
}