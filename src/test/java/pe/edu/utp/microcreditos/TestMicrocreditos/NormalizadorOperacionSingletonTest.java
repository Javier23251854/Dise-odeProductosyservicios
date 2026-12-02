package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.Test;
import pe.edu.utp.microcreditos.patron.singleton
        .NormalizadorOperacionSingleton;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NormalizadorOperacionSingletonTest {

    @Test
    void getInstance_devuelveSiempreLaMismaInstancia() {
        NormalizadorOperacionSingleton primeraInstancia =
                NormalizadorOperacionSingleton
                        .getInstance();

        NormalizadorOperacionSingleton segundaInstancia =
                NormalizadorOperacionSingleton
                        .getInstance();

        assertSame(
                primeraInstancia,
                segundaInstancia
        );
    }

    @Test
    void normalizaNumeroOperacionSinCambiarSuContenido() {
        NormalizadorOperacionSingleton singleton =
                NormalizadorOperacionSingleton
                        .getInstance();

        String resultado =
                singleton.normalizarNumeroOperacion(
                        "  PAG-001  "
                );

        assertEquals(
                "PAG-001",
                resultado
        );
    }

    @Test
    void normalizaMedioPagoSinCambiarSuContenido() {
        NormalizadorOperacionSingleton singleton =
                NormalizadorOperacionSingleton
                        .getInstance();

        String resultado =
                singleton.normalizarMedioPago(
                        "  TRANSFERENCIA  "
                );

        assertEquals(
                "TRANSFERENCIA",
                resultado
        );
    }

    @Test
    void normalizaNumeroOperacionSinEspaciosExternos() {
        NormalizadorOperacionSingleton singleton =
                NormalizadorOperacionSingleton
                        .getInstance();

        String resultado =
                singleton.normalizarNumeroOperacion(
                        "   OP-2026-0001   "
                );

        assertEquals(
                "OP-2026-0001",
                resultado
        );
    }

    @Test
    void normalizaMedioPagoConEspaciosInternos() {
        NormalizadorOperacionSingleton singleton =
                NormalizadorOperacionSingleton
                        .getInstance();

        String resultado =
                singleton.normalizarMedioPago(
                        "  TARJETA DE DÉBITO  "
                );

        assertEquals(
                "TARJETA DE DÉBITO",
                resultado
        );
    }

    @Test
    void normalizacionRechazaNumeroOperacionNulo() {
        NormalizadorOperacionSingleton singleton =
                NormalizadorOperacionSingleton
                        .getInstance();

        IllegalArgumentException exception =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> singleton
                                .normalizarNumeroOperacion(
                                        null
                                )
                );

        assertEquals(
                "El valor que se desea normalizar "
                        + "no puede ser nulo",
                exception.getMessage()
        );
    }

    @Test
    void normalizacionRechazaMedioPagoNulo() {
        NormalizadorOperacionSingleton singleton =
                NormalizadorOperacionSingleton
                        .getInstance();

        IllegalArgumentException exception =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> singleton
                                .normalizarMedioPago(
                                        null
                                )
                );

        assertEquals(
                "El valor que se desea normalizar "
                        + "no puede ser nulo",
                exception.getMessage()
        );
    }
}