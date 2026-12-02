package pe.edu.utp.microcreditos.credistock.support;

import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/credistock/v1/support/privacy")
public class PrivacyApiController {
    private final PrivacyService service;
    public PrivacyApiController(PrivacyService service) { this.service = service; }

    @PostMapping("/{accountId}/erase")
    public Object executeErasureRequest(@PathVariable String accountId) {
        return service.executeErasureRequest(accountId);
    }
}
