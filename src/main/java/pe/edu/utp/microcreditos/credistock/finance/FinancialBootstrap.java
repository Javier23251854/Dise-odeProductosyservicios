package pe.edu.utp.microcreditos.credistock.finance;

import java.util.Objects;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

@Configuration
public class FinancialBootstrap {
  @Bean
  @Order(40)
  ApplicationRunner financialSchema(JdbcTemplate db, Environment env) {
    return args -> {
      if (env.acceptsProfiles(Profiles.of("demo", "test"))
          && !env.acceptsProfiles(Profiles.of("test-postgres"))
          && env.getProperty("spring.datasource.url", "").startsWith("jdbc:h2:mem:"))
        new ResourceDatabasePopulator(
                new ClassPathResource("db/migration/V5__financial_simulations_and_ledger.sql"))
            .execute(Objects.requireNonNull(db.getDataSource()));
    };
  }
}
