package pe.edu.utp.microcreditos.credistock.risk;

import jakarta.validation.Valid;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/credistock/v1/risk")
public class RiskApiController {
  private final RiskCapacity capacity;
  private final RiskEvaluation evaluation;

  public RiskApiController(RiskCapacity c, RiskEvaluation e) {
    capacity = c;
    evaluation = e;
  }

  @GetMapping("/pools")
  public Object pools() {
    return capacity.pools();
  }

  @PostMapping("/pools")
  public Object createPool(@Valid @RequestBody RiskRequests.Pool r) {
    return capacity.createPool(r);
  }

  @PutMapping("/pools/{id}")
  public Object updatePool(@PathVariable String id, @Valid @RequestBody RiskRequests.Limit r) {
    return capacity.updatePool(id, r);
  }

  @PostMapping("/pools/{id}/expire")
  public Object expire(@PathVariable String id) {
    return capacity.expirePool(id);
  }

  @GetMapping("/lines")
  public Object lines() {
    return capacity.lines();
  }

  @PostMapping("/lines")
  public Object createLine(@Valid @RequestBody RiskRequests.Line r) {
    return capacity.createLine(r);
  }

  @PutMapping("/lines/{id}")
  public Object updateLine(@PathVariable String id, @Valid @RequestBody RiskRequests.Limit r) {
    return capacity.updateLine(id, r);
  }

  @GetMapping("/mandates")
  public Object mandates() {
    return capacity.mandates();
  }

  @PostMapping("/mandates")
  public Map<String, String> grant(@Valid @RequestBody RiskRequests.Mandate r) {
    capacity.grant(r);
    return Map.of("status", "SIM_GRANTED");
  }

  @DeleteMapping("/mandates/{account}")
  public Map<String, String> revoke(@PathVariable String account) {
    capacity.revoke(account);
    return Map.of("status", "REVOKED");
  }

  @GetMapping("/evaluations")
  public Object queue() {
    return evaluation.list();
  }

  @PostMapping("/evaluations")
  public Object create(@Valid @RequestBody RiskRequests.Evaluate r) {
    return evaluation.create(r);
  }

  @GetMapping("/evaluations/{id}")
  public Object get(@PathVariable String id) {
    return evaluation.get(id);
  }

  @PostMapping("/evaluations/{id}/decision")
  public Object decide(@PathVariable String id, @Valid @RequestBody RiskRequests.Decision r) {
    return evaluation.decide(id, r);
  }

  @PostMapping("/reservations/{id}/simulate-exposure")
  public Object simulate(@PathVariable String id, @Valid @RequestBody RiskRequests.Exposure r) {
    return capacity.transition(id, r);
  }
}
