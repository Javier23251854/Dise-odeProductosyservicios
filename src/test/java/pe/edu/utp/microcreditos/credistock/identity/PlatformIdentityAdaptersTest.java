package pe.edu.utp.microcreditos.credistock.identity;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import pe.edu.utp.microcreditos.credistock.SecurityFault;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PlatformIdentityAdaptersTest {
    private final IdentityRequests.ProviderWebhook request = new IdentityRequests.ProviderWebhook(
        "fixture-account", "fixture-ref", "OBSERVADA", Map.of(), "fixture-key");

    @Test void mockIsExplicitlySimulatedAndDelegatesSessionCheck() {
        var service = mock(OnboardingService.class);
        var controller = new MockIdentityApiController(service);
        var result = (Map<?, ?>) controller.mockBiometrics(new MockIdentityApiController.LabBiometrics("s", "k"));
        assertEquals("PASSED", result.get("status"));
        assertEquals(true, result.get("simulated"));
        assertFalse(result.containsKey("human"));
        assertFalse(result.containsKey("ocrMatch"));
        verify(service).markBiometricsPassed("s", "k");
    }

    @Test void invalidSessionCannotReturnSimulatedPass() {
        var service = mock(OnboardingService.class);
        doThrow(SecurityFault.invalid()).when(service).markBiometricsPassed("s", "k");
        var controller = new MockIdentityApiController(service);
        assertThrows(SecurityFault.class, () -> controller.mockBiometrics(new MockIdentityApiController.LabBiometrics("s", "k")));
    }

    @Test void adapterRegistrationRequiresBothAllowedProfileAndSwitch() {
        assertFalse(registered("local", "false", "true"));
        assertFalse(registered("local", "true", "false"));
        assertFalse(registered("demo", "false", "true"));
        assertFalse(registered("prod", "true", "true"));
        assertTrue(registered("local", "true", "true"));
        assertTrue(registered("test", "true", "true"));
    }

    private boolean registered(String profile, String enabled, String lab) {
        try (var context = new AnnotationConfigApplicationContext()) {
            var env = new MockEnvironment().withProperty("medudhai.lab.identity-mock-enabled", enabled)
                .withProperty("medudhai.lab.enabled", lab);
            env.setActiveProfiles(profile);
            context.setEnvironment(env);
            // Register the already constructed test double without bean lifecycle injection.
            context.getBeanFactory().registerSingleton("onboardingService", mock(OnboardingService.class));
            context.register(MockIdentityApiController.class);
            context.refresh();
            return context.getBeanNamesForType(MockIdentityApiController.class).length == 1;
        }
    }

    @Test void missingWeakOrIncorrectIntegrationTokenDoesNotInvokeService() {
        var service = mock(IdentityService.class);
        assertEquals(503, assertThrows(SecurityFault.class,
            () -> new IdentityApiController(service, "").webhook("anything", request)).status());
        assertEquals(503, assertThrows(SecurityFault.class,
            () -> new IdentityApiController(service, "short").webhook("short", request)).status());
        var configured = new IdentityApiController(service, "a".repeat(32));
        assertEquals(403, assertThrows(SecurityFault.class, () -> configured.webhook(null, request)).status());
        assertEquals(403, assertThrows(SecurityFault.class, () -> configured.webhook("b".repeat(32), request)).status());
        verifyNoInteractions(service);
    }

    @Test void matchingExternalTokenDelegatesWithoutReplacingAuthorization() {
        var service = mock(IdentityService.class);
        var configured = new IdentityApiController(service, "a".repeat(32));
        when(service.registerVerification(request)).thenReturn(Map.of("status", "PROCESSED"));
        assertEquals(Map.of("status", "PROCESSED"), configured.webhook("a".repeat(32), request));
        verify(service).registerVerification(request);
        when(service.registerVerification(request)).thenThrow(SecurityFault.denied());
        assertEquals(403, assertThrows(SecurityFault.class, () -> configured.webhook("a".repeat(32), request)).status());
    }
}
