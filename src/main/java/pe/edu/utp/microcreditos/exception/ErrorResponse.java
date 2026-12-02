package pe.edu.utp.microcreditos.exception;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Respuesta estándar para todos los errores expuestos por la API.
 *
 * @param timestamp fecha y hora del error
 * @param status código HTTP
 * @param error código funcional del error
 * @param message descripción general
 * @param path endpoint que produjo el error
 * @param errors errores específicos por campo; vacío cuando no aplica
 */
public record ErrorResponse(
        LocalDateTime timestamp,
        int status,
        String error,
        String message,
        String path,
        Map<String, String> errors
) {
}
