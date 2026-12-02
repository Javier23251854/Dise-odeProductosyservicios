package pe.edu.utp.microcreditos.credistock.servicing;

import java.util.Objects;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

@Configuration
public class ServicingBootstrap {
  @Bean
  @Order(80)
  ApplicationRunner servicingSchema(JdbcTemplate db, Environment env) {
    return args -> {
      boolean flywayEnabled = Boolean.parseBoolean(env.getProperty("spring.flyway.enabled", "true"));
      boolean memoryH2 = env.acceptsProfiles(Profiles.of("demo", "h2", "test"))
          && !env.acceptsProfiles(Profiles.of("test-postgres"))
          && env.getProperty("spring.datasource.url", "").startsWith("jdbc:h2:mem:");
      if (!flywayEnabled && memoryH2
          && env.acceptsProfiles(Profiles.of("demo", "test")))
        new ResourceDatabasePopulator(
                new ClassPathResource("db/migration/V9__servicing_projection.sql"),
                new ClassPathResource("db/migration/V11__payment_application.sql"),
                new ClassPathResource("db/migration/V12__payment_reversals.sql"),
                new ClassPathResource("db/migration/V13__identity_and_drafts.sql"),
                new ClassPathResource("db/migration/V14__support_and_billing.sql"),
                new ClassPathResource("db/migration/V15__state_machines_b02.sql"),
                new ClassPathResource("db/migration/V16__b13_advanced_features.sql"),
                new ClassPathResource("db/migration/V17__add_onboarding_fields.sql"),
                new ClassPathResource("db/migration/V18__payment_corrections.sql"),
                new ClassPathResource("db/migration/V19__onboarding_sessions.sql"),
                new ClassPathResource("db/migration/V23__add_commerce_financial_fields.sql"),
                new ClassPathResource("db/migration/V30_1__onboarding_registration_coordination.sql"),
                new ClassPathResource("db/migration/V30_2__onboarding_identity_provenance.sql"),
                new ClassPathResource("db/migration/V30_3__login_challenge_store.sql"),
                new ClassPathResource("db/migration/V30_4__login_challenge_credential_revision.sql"),
                new ClassPathResource("db/migration/V30_5__login_admission_budget.sql"),
                new ClassPathResource("db/migration/V30_6__registration_otp_proof_and_admission.sql"),
                new ClassPathResource("db/migration/V30_7__browser_session_transport.sql"),
                new ClassPathResource("db/migration/V35__onboarding_basic_screening.sql"))
            .execute(Objects.requireNonNull(db.getDataSource()));
      if (memoryH2) {
        try (var connection = Objects.requireNonNull(db.getDataSource()).getConnection()) {
          var metadata = connection.getMetaData();
          if (!"H2".equals(metadata.getDatabaseProductName())
              || !metadata.getURL().startsWith("jdbc:h2:mem:"))
            throw new IllegalStateException("P3-A: H2 identity reconciliation requires actual in-memory H2");
        }
        H2IdentityCheckParity.reconcile(db);
      }
    };
  }
}
