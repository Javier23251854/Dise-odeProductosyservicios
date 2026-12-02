package pe.edu.utp.microcreditos.credistock.servicing;
import org.springframework.web.bind.annotation.*;
import java.math.BigDecimal;

@RestController
@RequestMapping("/api/credistock/v1/servicing/restructure")
public class RestructureApiController {
    private final RestructureService s;
    public RestructureApiController(RestructureService s) { this.s = s; }
    
    public record ProposeReq(String accountId, BigDecimal newPrincipal) {}
    
    @PostMapping("/propose")
    public Object propose(@RequestBody ProposeReq q) { return s.propose(q.accountId(), q.newPrincipal()); }
    
    @PostMapping("/{id}/execute")
    public Object execute(@PathVariable String id) { return s.execute(id); }
}
