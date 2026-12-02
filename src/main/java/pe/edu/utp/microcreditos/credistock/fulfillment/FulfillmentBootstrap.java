package pe.edu.utp.microcreditos.credistock.fulfillment;

import java.util.Objects;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

@Configuration
public class FulfillmentBootstrap {
  @Bean
  @Order(70)
  ApplicationRunner fulfillmentSchema(JdbcTemplate db, Environment env) {
    return args -> {
      if (env.acceptsProfiles(Profiles.of("demo", "test"))
          && !env.acceptsProfiles(Profiles.of("test-postgres"))
          && env.getProperty("spring.datasource.url", "").startsWith("jdbc:h2:mem:"))
        new ResourceDatabasePopulator(
                new ClassPathResource("db/migration/V8__fulfillment_and_refunds.sql"))
            .execute(Objects.requireNonNull(db.getDataSource()));
    };
  }
}
