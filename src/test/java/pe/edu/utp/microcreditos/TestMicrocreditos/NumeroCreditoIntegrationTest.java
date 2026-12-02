package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import pe.edu.utp.microcreditos.repository.CorrelativoCreditoRepository;
import pe.edu.utp.microcreditos.service.NumeroCreditoService;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class NumeroCreditoIntegrationTest {

    private static final int CANTIDAD_NUMEROS = 16;

    @Autowired
    private NumeroCreditoService numeroCreditoService;

    @Autowired
    private CorrelativoCreditoRepository correlativoCreditoRepository;

    @AfterEach
    void limpiarRegistrosDePrueba() {
        correlativoCreditoRepository.deleteAll();
    }

    @Test
    void generaNumerosUnicosEnParalelo() {
        assertTimeoutPreemptively(
                Duration.ofSeconds(20),
                () -> {
                    ExecutorService executor =
                            Executors.newFixedThreadPool(8);

                    try {
                        List<Callable<String>> tareas =
                                new ArrayList<>();

                        for (int i = 0; i < CANTIDAD_NUMEROS; i++) {
                            tareas.add(
                                    numeroCreditoService
                                            ::generarSiguienteNumero
                            );
                        }

                        List<Future<String>> resultados =
                                executor.invokeAll(tareas);

                        Set<String> numeros = new HashSet<>();

                        for (Future<String> resultado : resultados) {
                            String numero = resultado.get();

                            assertTrue(
                                    numero.matches("CRE-\\d{8}")
                            );

                            numeros.add(numero);
                        }

                        assertEquals(
                                CANTIDAD_NUMEROS,
                                numeros.size(),
                                "No debe repetirse ningún número de crédito"
                        );
                    } finally {
                        executor.shutdownNow();
                    }
                }
        );
    }

    @Test
    void noReutilizaNumeroDespuesDeEliminarRegistros() {
        String primerNumero =
                numeroCreditoService.generarSiguienteNumero();

        correlativoCreditoRepository.deleteAll();
        correlativoCreditoRepository.flush();

        String segundoNumero =
                numeroCreditoService.generarSiguienteNumero();

        assertNotEquals(
                primerNumero,
                segundoNumero,
                "Un número consumido no debe volver a utilizarse"
        );
    }
}
