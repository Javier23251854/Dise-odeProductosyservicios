package pe.edu.utp.microcreditos.credistock.identity;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

/** Synthetic fixture, never a biometric or government identity verification. */
@RestController
@Profile({"local", "demo", "h2", "test", "test-postgres"})
@ConditionalOnProperty(name = {"medudhai.lab.enabled", "medudhai.lab.identity-mock-enabled"}, havingValue = "true")
@RequestMapping("/api/credistock/v1/public/identity")
public class MockIdentityApiController {
    private final OnboardingService onboardingService;

    public MockIdentityApiController(OnboardingService onboardingService) {
        this.onboardingService = onboardingService;
    }

    public record LabBiometrics(
        @NotBlank @Size(max = 100) String sessionId,
        @NotBlank @Size(max = 200) String secretKey) {}

    @PostMapping("/mock-biometrics")
    public Object mockBiometrics(@Valid @RequestBody LabBiometrics payload) {
        // The real onboarding service enforces session credentials, expiration and state.
        // No process execution, image interpretation, external provider or fallback exists.
        onboardingService.markBiometricsPassed(payload.sessionId(), payload.secretKey());
        return Map.of("status", "PASSED", "simulated", true, "identityProvenance", OnboardingService.LAB_PROVENANCE,
            "reason", "Simulación de laboratorio; no verifica identidad, rostro, OCR ni RENIEC.");
    }
}
