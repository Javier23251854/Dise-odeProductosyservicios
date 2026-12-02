package pe.edu.utp.microcreditos.credistock.billing;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/credistock/v1/billing")
public class BillingApiController {
    private final BillingService service;
    public BillingApiController(BillingService service) { this.service = service; }
    @PostMapping("/events")
    public Object record(@Valid @RequestBody BillingRequests.EventCreate q) { return service.recordEvent(q); }
}
