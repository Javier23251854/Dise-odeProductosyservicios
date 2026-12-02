package pe.edu.utp.microcreditos.credistock.support;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/credistock/v1/support")
public class SupportApiController {
    private final SupportService service;

    public SupportApiController(SupportService service) {
        this.service = service;
    }

    @PostMapping("/tickets")
    public Object createTicket(@Valid @RequestBody SupportRequests.TicketCreate q) {
        return service.createTicket(q);
    }

    @PostMapping("/tickets/{id}/resolve")
    public Object resolveTicket(@PathVariable String id, @Valid @RequestBody SupportRequests.TicketResolve q) {
        return service.resolveTicket(id, q);
    }
    
    @PostMapping("/collections")
    public Object registerCollectionNotice(@Valid @RequestBody SupportRequests.CollectionNotice q) {
        return service.registerCollectionNotice(q);
    }
}
