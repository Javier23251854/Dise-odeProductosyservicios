package pe.edu.utp.microcreditos.TestMicrocreditos;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import pe.edu.utp.microcreditos.config.BaselineEnvironmentGuard;
import static org.junit.jupiter.api.Assertions.*;

class BaselineGuardTest {
    @Test void rechazaModoReal() {
        var env = new MockEnvironment().withProperty("app.integrations.mode", "real");
        assertThrows(IllegalStateException.class,
                () -> new BaselineEnvironmentGuard(env).afterPropertiesSet());
    }
    @Test void rechazaPerfilProduccionAunqueSeDeclareSimulado() {
        var env = new MockEnvironment().withProperty("app.integrations.mode", "simulated");
        env.setActiveProfiles("prod");
        assertThrows(IllegalStateException.class,
                () -> new BaselineEnvironmentGuard(env).afterPropertiesSet());
    }
    @Test void permiteEntornoLocalSimulado() {
        var env = new MockEnvironment().withProperty("app.integrations.mode", "simulated");
        env.setActiveProfiles("local");
        assertDoesNotThrow(() -> new BaselineEnvironmentGuard(env).afterPropertiesSet());
    }
}
