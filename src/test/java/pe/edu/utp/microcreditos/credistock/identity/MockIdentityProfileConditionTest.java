package pe.edu.utp.microcreditos.credistock.identity;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;

class MockIdentityProfileConditionTest {
  private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
      .withInitializer(context -> {
        var sources = context.getEnvironment().getPropertySources();
        sources.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        sources.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        // A fully constructed test double, not a managed OnboardingService bean.
        // Spring must not inject real OTP/crypto/transaction dependencies into it.
        context.getBeanFactory().registerSingleton("onboardingService", Mockito.mock(OnboardingService.class));
      })
      .withUserConfiguration(MockIdentityApiController.class);

  private void expect(String profile, String lab, String mock, boolean expected) {
    contextRunner.withInitializer(context -> context.getEnvironment().setActiveProfiles(profile))
        .withPropertyValues("spring.profiles.active=" + profile,
        "medudhai.lab.enabled=" + lab, "medudhai.lab.identity-mock-enabled=" + mock)
        .run(context -> {
          assertNull(context.getStartupFailure());
          assertEquals(expected, context.containsBean("mockIdentityApiController"));
        });
  }

  @Test void mockIdentityControllerIsDisabledWhenProdProfileActive() {
    expect("prod", "true", "true", false);
    expect("staging", "true", "true", false);
    expect("unknown", "true", "true", false);
  }

  @Test void mockIdentityControllerIsEnabledOnlyWithBothFlagsInAllowedProfile() {
    for (String profile : new String[]{"local", "demo", "h2", "test", "test-postgres"}) {
      expect(profile, "true", "true", true);
      expect(profile, "false", "true", false);
      expect(profile, "true", "false", false);
      expect(profile, "false", "false", false);
    }
  }

  @Test void absentFlagsFailClosed() {
    contextRunner.withInitializer(context -> context.getEnvironment().setActiveProfiles("test"))
        .withPropertyValues("spring.profiles.active=test")
        .run(context -> {
          assertNull(context.getStartupFailure());
          assertNull(context.getEnvironment().getProperty("medudhai.lab.enabled"));
          assertNull(context.getEnvironment().getProperty("medudhai.lab.identity-mock-enabled"));
          assertFalse(context.containsBean("mockIdentityApiController"));
        });
  }
}
