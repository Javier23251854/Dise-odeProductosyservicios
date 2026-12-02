package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import pe.edu.utp.microcreditos.config.GlobalExceptionHandler;
import pe.edu.utp.microcreditos.exception.ErrorResponse;
import java.lang.reflect.Method;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class GlobalExceptionHandlerTypeMismatchTest {

    @Test
    void requiredTypeNuloNoProduceNullPointerException()
            throws Exception {

        Method method = GlobalExceptionHandlerTypeMismatchTest.class
                .getDeclaredMethod(
                        "endpointSimulado",
                        Integer.class
                );

        MethodParameter parameter =
                new MethodParameter(method, 0);

        MethodArgumentTypeMismatchException exception =
                new MethodArgumentTypeMismatchException(
                        "valor-invalido",
                        null,
                        "id",
                        parameter,
                        new IllegalArgumentException(
                                "Conversión inválida"
                        )
                );

        MockHttpServletRequest request =
                new MockHttpServletRequest(
                        "GET",
                        "/api/creditos/valor-invalido"
                );

        GlobalExceptionHandler handler =
                new GlobalExceptionHandler();

        ResponseEntity<ErrorResponse> response =
                handler.handleTypeMismatch(
                        exception,
                        request
                );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                response.getStatusCode()
        );

        assertNotNull(response.getBody());

        assertEquals(
                "TYPE_MISMATCH",
                response.getBody().error()
        );

        assertEquals(
                "El valor debe tener el tipo requerido",
                response.getBody().errors().get("id")
        );
    }

    @SuppressWarnings("unused")
    private void endpointSimulado(Integer id) {
        // Método utilizado únicamente para construir MethodParameter.
    }
}

