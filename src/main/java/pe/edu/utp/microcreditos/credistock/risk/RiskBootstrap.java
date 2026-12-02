package pe.edu.utp.microcreditos.credistock.risk;

import java.time.*;
import java.util.*;
import org.springframework.boot.ApplicationRunner;
import pe.edu.utp.microcreditos.credistock.BootstrapSeedPolicy;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

@Configuration
public class RiskBootstrap {
  @Bean
  @Order(50)
  ApplicationRunner riskSchema(JdbcTemplate db, Environment env) {
    return args -> {
      boolean flywayEnabled = Boolean.parseBoolean(env.getProperty("spring.flyway.enabled", "true"));
      boolean ephemeral =
          !flywayEnabled
              && env.acceptsProfiles(Profiles.of("demo", "test"))
              && !env.acceptsProfiles(Profiles.of("test-postgres"))
              && env.getProperty("spring.datasource.url", "").startsWith("jdbc:h2:mem:");
      if (ephemeral) {
        new ResourceDatabasePopulator(
                new ClassPathResource("db/migration/V6__risk_decisions_and_capacity.sql"))
            .execute(Objects.requireNonNull(db.getDataSource()));
        try {
          List<Map<String, Object>> checks = db.queryForList(
              "SELECT tc.CONSTRAINT_NAME, cc.CHECK_CLAUSE FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS tc "
                  + "JOIN INFORMATION_SCHEMA.CHECK_CONSTRAINTS cc ON tc.CONSTRAINT_NAME = cc.CONSTRAINT_NAME "
                  + "WHERE UPPER(tc.TABLE_NAME) = 'CS_RISK_EVALUATION'");
          for (Map<String, Object> row : checks) {
            String clause = String.valueOf(row.get("CHECK_CLAUSE")).toUpperCase();
            if (clause.contains("POLICY_ID") && !clause.contains("CS-EVAL-SIM-2")) {
              db.execute("ALTER TABLE cs_risk_evaluation DROP CONSTRAINT " + row.get("CONSTRAINT_NAME"));
            }
          }
        } catch (Exception ignored) {
        }
        new ResourceDatabasePopulator(
                new ClassPathResource("db/migration/V24__risk_transactional_features_v2.sql"))
            .execute(Objects.requireNonNull(db.getDataSource()));
      }
      if (BootstrapSeedPolicy.enabled(env))
        for (String suffix : List.of("a", "b")) {
          String entity = "entidad-" + suffix, pool = "pool-" + suffix, line = "line-" + suffix;
          if (db.queryForObject("select count(*) from cs_risk_pool where id=?", Integer.class, pool)
              > 0) continue;
          String commerce =
              db.queryForObject(
                  "select c.id from cs_commerce c join cs_account a on a.id=c.owner_account where"
                      + " a.username=?",
                  String.class,
                  "comercio-" + suffix);
          db.update(
              "insert into cs_risk_pool values(?,?,?,1000,true,0)",
              pool,
              entity,
              "SIM-FONDO-" + suffix);
          db.update(
              "insert into cs_risk_line values(?,?,?,?,500,true,0)", line, entity, pool, commerce);
          for (String username : List.of("admin-" + suffix, "analista-" + suffix))
            for (String account :
                db.query(
                    "select id from cs_account where username=?",
                    (r, n) -> r.getString(1),
                    username))
              db.update(
                  "insert into cs_risk_mandate values(?,?,10000,?,?)",
                  entity,
                  account,
                  LocalDate.now(ZoneOffset.UTC).plusYears(1),
                  "SIM-FACULTAD-DEMO");
        }
    };
  }
}
