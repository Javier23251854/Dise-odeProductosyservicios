package pe.edu.utp.microcreditos.credistock.conditional;

import java.util.Objects;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

@Configuration
public class ConditionalBootstrap {
  @Bean
  @Order(75) // after historic V8 fulfillment, before servicing
  ApplicationRunner conditionalTestSchema(JdbcTemplate db, Environment env) {
    return args -> {
      boolean flywayEnabled = Boolean.parseBoolean(env.getProperty("spring.flyway.enabled", "true"));
      boolean ephemeral = !flywayEnabled
          && env.acceptsProfiles(Profiles.of("demo", "test"))
          && !env.acceptsProfiles(Profiles.of("test-postgres"))
          && env.getProperty("spring.datasource.url", "").startsWith("jdbc:h2:mem:");
      boolean alreadyPresent = false;
      try {
        Integer count = db.queryForObject(
            "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE UPPER(TABLE_NAME) = 'CS_CONDITIONAL_COMMITMENT'",
            Integer.class);
        alreadyPresent = count != null && count > 0;
      } catch (Exception ignored) {
      }
      if (ephemeral && !alreadyPresent) {
        ResourceDatabasePopulator scripts = new ResourceDatabasePopulator(
            new ClassPathResource("db/migration/V25__conditional_funding_pre_disbursement.sql"),
            new ClassPathResource("db/migration/V26__conditional_tranche_servicing.sql"),
            new ClassPathResource("db/migration/V27__conditional_tranche_refunds_and_adjustments.sql"));
        scripts.setContinueOnError(false);
        scripts.execute(Objects.requireNonNull(db.getDataSource()));
      }
    };
  }
}
