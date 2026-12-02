package pe.edu.utp.microcreditos.credistock.commercial;
import org.springframework.web.bind.annotation.*;
import java.math.BigDecimal;

@RestController
@RequestMapping("/api/credistock/v1/commercial/replenishment")
public class ReplenishmentApiController {
    private final ReplenishmentService s;
    public ReplenishmentApiController(ReplenishmentService s) { this.s = s; }
    
    public record SuggestReq(String commerceId, String supplierId, String productId, BigDecimal quantity) {}
    
    @PostMapping("/suggest")
    public Object suggest(@RequestBody SuggestReq q) { 
        return s.suggest(q.commerceId(), q.supplierId(), q.productId(), q.quantity()); 
    }
}
