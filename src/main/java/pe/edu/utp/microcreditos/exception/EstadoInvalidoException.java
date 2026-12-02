package pe.edu.utp.microcreditos.exception;

public class EstadoInvalidoException extends RuntimeException {

    public EstadoInvalidoException(String tipoEstado, String valor) {
        super("Valor inválido para " + tipoEstado + ": " + valor);
    }
}
