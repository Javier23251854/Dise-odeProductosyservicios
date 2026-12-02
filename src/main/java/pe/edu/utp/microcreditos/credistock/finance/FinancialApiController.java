package pe.edu.utp.microcreditos.credistock.finance;

import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/credistock/v1/finance")
public class FinancialApiController {
  private final FinancialService finance;
  private final FinancialLedger ledger;

  public FinancialApiController(FinancialService finance, FinancialLedger ledger) {
    this.finance = finance;
    this.ledger = ledger;
  }

  @PostMapping("/preview")
  public FinancialEngine.Schedule preview(@RequestBody FinancialEngine.Terms terms) {
    return finance.preview(terms);
  }

  @PostMapping("/simulations")
  public Map<String, Object> create(@Valid @RequestBody FinancialRequests.Simulation request) {
    return finance.create(request);
  }

  @GetMapping("/simulations")
  public List<Map<String, Object>> list() {
    return finance.list();
  }

  @GetMapping("/simulations/{id}")
  public Map<String, Object> get(@PathVariable String id) {
    return finance.get(id);
  }

  @GetMapping("/simulations/{id}/liquidation")
  public FinancialContracts.Liquidation liquidation(
      @PathVariable String id, @RequestParam int paidThrough, @RequestParam LocalDate date) {
    return finance.liquidation(id, paidThrough, date);
  }

  @PostMapping("/simulations/{id}/book")
  public Map<String, Object> open(@PathVariable String id) {
    return ledger.open(id);
  }

  @GetMapping("/books/{id}")
  public Map<String, Object> book(
      @PathVariable String id, @RequestParam(required = false) LocalDate asOf) {
    return ledger.get(id, asOf);
  }

  @PostMapping("/books/{id}/entries")
  public Map<String, Object> post(
      @PathVariable String id, @Valid @RequestBody FinancialRequests.Entry request) {
    return ledger.post(id, request);
  }

  @PostMapping("/books/{id}/entries/{entry}/reversals")
  public Map<String, Object> reverse(
      @PathVariable String id,
      @PathVariable String entry,
      @Valid @RequestBody FinancialRequests.Reversal request) {
    return ledger.reverse(id, entry, request);
  }
}
