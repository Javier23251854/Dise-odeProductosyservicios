package pe.edu.utp.microcreditos.credistock;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class BootstrapSeedPolicyTest {
  private static MockEnvironment env(String profile) {
    var e = new MockEnvironment();
    e.setActiveProfiles(profile);
    return e;
  }

  @Test void localDoesNotSeedByDefault() {
    assertFalse(BootstrapSeedPolicy.enabled(env("local")));
  }

  @Test void localRequiresExplicitOptIn() {
    var e = env("local");
    e.setProperty("app.bootstrap.seed-demo", "true");
    assertTrue(BootstrapSeedPolicy.enabled(e));
    e.setProperty("app.bootstrap.seed-demo", "false");
    assertFalse(BootstrapSeedPolicy.enabled(e));
  }

  @Test void demoAndTestRetainExistingFixtures() {
    assertTrue(BootstrapSeedPolicy.enabled(env("demo")));
    assertTrue(BootstrapSeedPolicy.enabled(env("test")));
  }

  @Test void productionNeverSeedsEvenWithExplicitOptIn() {
    var e = env("prod");
    e.setProperty("app.bootstrap.seed-demo", "true");
    assertFalse(BootstrapSeedPolicy.enabled(e));
  }

  @Test void unspecifiedProfileDoesNotSeed() {
    assertFalse(BootstrapSeedPolicy.enabled(new MockEnvironment()));
  }
}
