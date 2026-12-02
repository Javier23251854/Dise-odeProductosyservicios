package pe.edu.utp.microcreditos.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * Define la zona horaria de negocio utilizada por toda la aplicación.
 */
@Configuration
public class TimeConfig {

    public static final ZoneId ZONA_NEGOCIO =
            ZoneId.of("America/Lima");

    @Bean
    public Clock clock() {
        return Clock.system(ZONA_NEGOCIO);
    }
}
