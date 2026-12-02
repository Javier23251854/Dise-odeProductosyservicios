package pe.edu.utp.microcreditos;

import static org.junit.jupiter.api.Assertions.*;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

class FlywayH2MigrationTest {

  @Test
  void pruebaFlywaySobreH2Memoria() {
    String url = "jdbc:h2:mem:flyway_test_" + System.currentTimeMillis() + ";DB_CLOSE_DELAY=-1;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE";
    var flyway =
        Flyway.configure()
            .dataSource(url, "sa", "")
            .locations("classpath:db/migration")
            .cleanDisabled(true)
            .load();
    var result = flyway.migrate();
    assertTrue(result.migrationsExecuted >= 26, "Deben ejecutarse las 26 migraciones en H2");
    flyway.validate();
    assertEquals(0, flyway.migrate().migrationsExecuted, "Segunda migración debe ser idempotente");
  }
}
