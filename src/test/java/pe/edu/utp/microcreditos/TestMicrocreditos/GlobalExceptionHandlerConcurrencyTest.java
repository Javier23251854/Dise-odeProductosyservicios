package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import pe.edu.utp.microcreditos.config.GlobalExceptionHandler;
import pe.edu.utp.microcreditos.exception.ErrorResponse;
import pe.edu.utp.microcreditos.model.Credito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class GlobalExceptionHandlerConcurrencyTest {

    @Test
    void conflictoOptimistaRetorna409() {
        GlobalExceptionHandler handler =
                new GlobalExceptionHandler();

        MockHttpServletRequest request =
                new MockHttpServletRequest(
                        "PUT",
                        "/api/creditos/1"
                );

        ObjectOptimisticLockingFailureException exception =
                new ObjectOptimisticLockingFailureException(
                        Credito.class,
                        1L
                );

        ResponseEntity<ErrorResponse> response =
                handler.handleOptimisticLock(
                        exception,
                        request
                );

        assertEquals(
                HttpStatus.CONFLICT,
                response.getStatusCode()
        );

        assertNotNull(
                response.getBody()
        );

        assertEquals(
                "CONCURRENT_MODIFICATION",
                response.getBody().error()
        );

        assertEquals(
                "/api/creditos/1",
                response.getBody().path()
        );
    }
}