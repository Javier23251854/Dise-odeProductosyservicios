package pe.edu.utp.microcreditos.credistock.sync;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.credistock.SecureApiController;

@RestController
@RequestMapping("/api/credistock/v1/sync")
public class SyncApiController {
    private final SyncService service;

    public SyncApiController(SyncService service) {
        this.service = service;
    }

    @PostMapping("/drafts")
    public Object upload(@Valid @RequestBody SyncRequests.DraftUpload q) {
        return service.uploadDraft(q);
    }

    @GetMapping("/drafts")
    public Object list() {
        return service.getPendingDrafts();
    }

    @DeleteMapping("/drafts/{id}")
    public Object discard(@PathVariable String id) {
        return service.discardDraft(id);
    }
    
    @PostMapping("/drafts/execute")
    public Object executeDrafts() {
        return service.executeDrafts();
    }
}
