package pe.edu.utp.microcreditos.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/** La entrega B01 solo habilita entornos simulados y locales. */
@Component
public class BaselineEnvironmentGuard implements InitializingBean {
    private final Environment environment;

    public BaselineEnvironmentGuard(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void afterPropertiesSet() {
        if ((environment.acceptsProfiles(Profiles.of("prod", "production")) && !environment.acceptsProfiles(Profiles.of("test")))
                || !"simulated".equals(environment.getProperty("app.integrations.mode"))) {
            throw new IllegalStateException(
                    "El bloque 1 no habilita producción ni integraciones financieras reales.");
        }
    }
}

