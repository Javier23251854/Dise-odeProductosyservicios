package pe.edu.utp.microcreditos.credistock;

import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/** Control explícito del sembrado de datos sintéticos. No afecta a Flyway ni a fixtures de test. */
public final class BootstrapSeedPolicy {
  private BootstrapSeedPolicy() {}

  public static boolean enabled(Environment env) {
    if (env.acceptsProfiles(Profiles.of("prod"))) return false;
    if (env.acceptsProfiles(Profiles.of("demo", "test"))) return true;
    return env.acceptsProfiles(Profiles.of("local"))
        && env.getProperty("app.bootstrap.seed-demo", Boolean.class, false);
  }
}
