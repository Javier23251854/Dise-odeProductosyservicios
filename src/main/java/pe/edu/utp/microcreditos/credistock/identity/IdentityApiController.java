package pe.edu.utp.microcreditos.credistock.identity;

import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.credistock.SecurityFault;

@RestController
@RequestMapping("/api/credistock/v1/identity")
public class IdentityApiController {
    private final IdentityService service;
    private final String integrationToken;

    public IdentityApiController(IdentityService service,
        @Value("${medudhai.identity.integration-token:}") String integrationToken) {
        this.service = service;
        this.integrationToken = integrationToken;
    }

    @PostMapping("/integrator/webhook")
    public Object webhook(@RequestHeader(value = "X-Integration-Token", required = false) String token,
                          @Valid @RequestBody IdentityRequests.ProviderWebhook q) {
        if (integrationToken == null || integrationToken.isBlank()) {
            throw new SecurityFault(503, "Integración de identidad no habilitada");
        }
        if (integrationToken.length() < 32 || !integrationToken.equals(integrationToken.strip())) {
            throw new SecurityFault(503, "Configuración de integración no válida");
        }
        if (token == null || !MessageDigest.isEqual(
                integrationToken.getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8))) {
            throw SecurityFault.denied();
        }
        // Existing server-side role and tenant checks remain authoritative.
        return service.registerVerification(q);
    }

    @GetMapping("/accounts/{id}/verifications")
    public Object list(@PathVariable String id) {
        return service.getVerifications(id);
    }
}
