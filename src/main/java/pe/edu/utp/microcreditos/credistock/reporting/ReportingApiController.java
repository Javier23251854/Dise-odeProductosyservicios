package pe.edu.utp.microcreditos.credistock.reporting;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/credistock/v1/reports")
public class ReportingApiController {
    private final ReportingService service;
    public ReportingApiController(ReportingService service) { this.service = service; }
    @GetMapping("/portfolio")
    public Object portfolio() { return service.portfolioSummary(); }
}
