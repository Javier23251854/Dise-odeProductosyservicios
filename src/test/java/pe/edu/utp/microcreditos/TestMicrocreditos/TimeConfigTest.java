package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.Test;
import pe.edu.utp.microcreditos.config.TimeConfig;

import java.time.Clock;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TimeConfigTest {

    @Test
    void zonaDeNegocioEsAmericaLima() {
        assertEquals(
                "America/Lima",
                TimeConfig.ZONA_NEGOCIO.getId()
        );
    }

    @Test
    void clockUtilizaLaZonaDeNegocio() {
        Clock clock = new TimeConfig().clock();

        assertEquals(
                TimeConfig.ZONA_NEGOCIO,
                clock.getZone()
        );
    }
}

