package pe.edu.utp.microcreditos.config;

import jakarta.persistence.OptimisticLockException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import pe.edu.utp.microcreditos.exception.ErrorResponse;
import pe.edu.utp.microcreditos.exception.EstadoInvalidoException;
import pe.edu.utp.microcreditos.exception.RecursoNoEncontradoException;
import pe.edu.utp.microcreditos.exception.ReglaNegocioException;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Centraliza las excepciones de validación, dominio, concurrencia y servidor,
 * y las transforma en una respuesta uniforme para todos los endpoints REST.
 * Los métodos anotados con {@link ExceptionHandler} son invocados por Spring
 * mediante su infraestructura MVC, aunque no tengan llamadas directas
 * en el código.
 */
@Slf4j
@RestControllerAdvice
@SuppressWarnings("unused")
public class GlobalExceptionHandler {

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleRutaNoEncontrada(
            NoResourceFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                "La ruta solicitada no existe", request, Collections.emptyMap());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMetodoNoPermitido(
            HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        ResponseEntity<ErrorResponse> response = build(HttpStatus.METHOD_NOT_ALLOWED,
                "METHOD_NOT_ALLOWED", "El método HTTP no está permitido para esta ruta",
                request, Collections.emptyMap());
        return ResponseEntity.status(response.getStatusCode())
                .headers(ex.getHeaders()).body(response.getBody());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(
            MethodArgumentNotValidException ex,
            HttpServletRequest request) {

        Map<String, String> fieldErrors = new LinkedHashMap<>();

        ex.getBindingResult()
                .getFieldErrors()
                .forEach(error -> fieldErrors.putIfAbsent(
                        error.getField(),
                        error.getDefaultMessage()
                ));

        return build(
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR",
                "Los datos enviados no son válidos",
                request,
                fieldErrors
        );
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolation(
            ConstraintViolationException ex,
            HttpServletRequest request) {

        Map<String, String> violations = new LinkedHashMap<>();

        ex.getConstraintViolations()
                .forEach(violation -> violations.putIfAbsent(
                        violation.getPropertyPath().toString(),
                        violation.getMessage()
                ));

        return build(
                HttpStatus.BAD_REQUEST,
                "CONSTRAINT_VIOLATION",
                "Uno o más parámetros no son válidos",
                request,
                violations
        );
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleMalformedJson(
            HttpMessageNotReadableException ex,
            HttpServletRequest request) {

        log.warn(
                "JSON inválido recibido en {}",
                request.getRequestURI()
        );

        return build(
                HttpStatus.BAD_REQUEST,
                "MALFORMED_JSON",
                "El cuerpo de la solicitud contiene JSON inválido "
                        + "o valores incompatibles",
                request,
                Collections.emptyMap()
        );
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex,
            HttpServletRequest request) {

        /*
         * getRequiredType() puede devolver null. Se almacena el resultado
         * una sola vez antes de utilizarlo para evitar una posible NPE.
         */
        Class<?> requiredType = ex.getRequiredType();

        String expectedType = requiredType == null
                ? "requerido"
                : requiredType.getSimpleName();

        Map<String, String> errors = Map.of(
                ex.getName(),
                "El valor debe tener el tipo " + expectedType
        );

        return build(
                HttpStatus.BAD_REQUEST,
                "TYPE_MISMATCH",
                "Un parámetro tiene un formato incorrecto",
                request,
                errors
        );
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParameter(
            MissingServletRequestParameterException ex,
            HttpServletRequest request) {

        Map<String, String> errors = Map.of(
                ex.getParameterName(),
                "El parámetro es obligatorio"
        );

        return build(
                HttpStatus.BAD_REQUEST,
                "MISSING_PARAMETER",
                "Falta un parámetro obligatorio",
                request,
                errors
        );
    }

    @ExceptionHandler(RecursoNoEncontradoException.class)
    public ResponseEntity<ErrorResponse> handleRecursoNoEncontrado(
            RecursoNoEncontradoException ex,
            HttpServletRequest request) {

        return build(
                HttpStatus.NOT_FOUND,
                "RESOURCE_NOT_FOUND",
                ex.getMessage(),
                request,
                Collections.emptyMap()
        );
    }

    @ExceptionHandler(ReglaNegocioException.class)
    public ResponseEntity<ErrorResponse> handleReglaNegocio(
            ReglaNegocioException ex,
            HttpServletRequest request) {

        return build(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "BUSINESS_RULE_VIOLATION",
                ex.getMessage(),
                request,
                Collections.emptyMap()
        );
    }

    @ExceptionHandler(EstadoInvalidoException.class)
    public ResponseEntity<ErrorResponse> handleEstadoInvalido(
            EstadoInvalidoException ex,
            HttpServletRequest request) {

        return build(
                HttpStatus.BAD_REQUEST,
                "INVALID_STATE",
                ex.getMessage(),
                request,
                Collections.emptyMap()
        );
    }

    @ExceptionHandler({
            OptimisticLockingFailureException.class,
            OptimisticLockException.class
    })
    public ResponseEntity<ErrorResponse> handleOptimisticLock(
            Exception ex,
            HttpServletRequest request) {

        log.warn(
                "Conflicto de concurrencia al procesar {}: {}",
                request.getRequestURI(),
                ex.getMessage()
        );

        return build(
                HttpStatus.CONFLICT,
                "CONCURRENT_MODIFICATION",
                "El registro fue modificado por otra operación. "
                        + "Actualice los datos e intente nuevamente.",
                request,
                Collections.emptyMap()
        );
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleIllegalArgument(
            IllegalArgumentException ex,
            HttpServletRequest request) {

        return build(
                HttpStatus.BAD_REQUEST,
                "INVALID_ARGUMENT",
                ex.getMessage(),
                request,
                Collections.emptyMap()
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneral(
            Exception ex,
            HttpServletRequest request) {

        log.error(
                "Error no controlado al procesar {}",
                request.getRequestURI(),
                ex
        );

        return build(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "INTERNAL_ERROR",
                "Error interno del servidor. Contacte al administrador.",
                request,
                Collections.emptyMap()
        );
    }

    private ResponseEntity<ErrorResponse> build(
            HttpStatus status,
            String errorCode,
            String message,
            HttpServletRequest request,
            Map<String, String> errors) {

        Map<String, String> safeErrors = errors == null
                ? Collections.emptyMap()
                : errors;

        ErrorResponse body = new ErrorResponse(
                LocalDateTime.now(TimeConfig.ZONA_NEGOCIO),
                status.value(),
                errorCode,
                message,
                request.getRequestURI(),
                safeErrors
        );

        return ResponseEntity.status(status).body(body);
    }
}
