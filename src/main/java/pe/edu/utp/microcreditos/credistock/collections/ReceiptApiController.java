package pe.edu.utp.microcreditos.credistock.collections;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/credistock/v1/receipts")
public class ReceiptApiController {
  final ReceiptService service;

  public ReceiptApiController(ReceiptService service) {
    this.service = service;
  }

  @GetMapping
  public Object list() {
    return service.list();
  }

  @GetMapping("/by-reference/{ref}")
  public Object get(@PathVariable String ref) {
    return service.get(ref);
  }

  @GetMapping("/accounts/{id}")
  public Object account(@PathVariable String id) {
    return service.forAccount(id);
  }

  @PostMapping("/banks")
  public Object bank(@Valid @RequestBody ReceiptRequests.Bank q) {
    return service.bank(q);
  }

  @PostMapping("/banks/resolve")
  public Object resolve(@Valid @RequestBody ReceiptRequests.Resolve q) {
    return service.resolve(q);
  }

  @PostMapping("/notices")
  public Object notice(@Valid @RequestBody ReceiptRequests.Notice q) {
    return service.notice(q);
  }

  @PostMapping("/reconcile")
  public Object reconcile(@Valid @RequestBody ReceiptRequests.Reconcile q) {
    return service.reconcile(q);
  }
}
