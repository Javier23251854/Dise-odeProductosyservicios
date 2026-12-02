package pe.edu.utp.microcreditos.credistock.collateral;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/credistock/v1/collateral")
public class CollateralApiController {
    private final CollateralService s;
    public CollateralApiController(CollateralService s) { this.s = s; }
    @PostMapping
    public Object register(@Valid @RequestBody CollateralRequests.Register q) { return s.register(q); }
    @PostMapping("/link")
    public Object link(@Valid @RequestBody CollateralRequests.Link q) { return s.linkToCredit(q); }
    @PostMapping("/{id}/execute")
    public Object execute(@PathVariable String id, @Valid @RequestBody CollateralRequests.Command q) { return s.executeCollateral(id, q); }
    @PostMapping("/{id}/release")
    public Object release(@PathVariable String id, @Valid @RequestBody CollateralRequests.Command q) { return s.releaseCollateral(id, q); }
}
