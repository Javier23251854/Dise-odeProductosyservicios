package pe.edu.utp.microcreditos.credistock.extensions;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/credistock/v1/extensions")
public class ExtensionApiController {
    private final ExtensionService service;

    public ExtensionApiController(ExtensionService service) {
        this.service = service;
    }

    @PostMapping("/reschedule/propose")
    public Object proposeRescheduling(@Valid @RequestBody ExtensionRequests.RescheduleProposal q) {
        return service.proposeRescheduling(q);
    }

    @PostMapping("/reschedule/accept")
    public Object acceptRescheduling(@Valid @RequestBody ExtensionRequests.RescheduleAccept q) {
        return service.acceptRescheduling(q);
    }

    @PostMapping("/guarantees")
    public Object registerGuarantee(@Valid @RequestBody ExtensionRequests.GuaranteeRegister q) {
        return service.registerGuarantee(q);
    }

    @PostMapping("/replenishments")
    public Object suggestReplenishment(@Valid @RequestBody ExtensionRequests.ReplenishmentSuggest q) {
        return service.suggestReplenishment(q);
    }
}
