package pe.edu.utp.microcreditos.credistock.disbursement;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/credistock/v1/origination")
public class CreditApiController {
  final CreditService credit;
  final PaymentDispatcher payments;

  public CreditApiController(CreditService c, PaymentDispatcher p) {
    credit = c;
    payments = p;
  }

  @GetMapping("/offers")
  public Object list() {
    return credit.list();
  }

  @PostMapping("/offers")
  public Object issue(@Valid @RequestBody CreditRequests.Offer r) {
    return credit.issue(r);
  }

  @GetMapping("/offers/{id}")
  public Object get(@PathVariable String id) {
    return credit.get(id);
  }

  @PostMapping("/offers/{id}/accept")
  public Object accept(@PathVariable String id, @Valid @RequestBody CreditRequests.Accept r) {
    return credit.accept(id, r);
  }

  @PostMapping("/offers/{id}/authorize")
  public Object authorize(@PathVariable String id, @Valid @RequestBody CreditRequests.Command r) {
    return credit.authorize(id, r);
  }

  @PostMapping("/offers/{id}/cancel")
  public Object cancel(@PathVariable String id, @Valid @RequestBody CreditRequests.Command r) {
    return credit.cancel(id, r);
  }

  @PostMapping("/payments/{id}/dispatch")
  public Object dispatch(@PathVariable String id, @Valid @RequestBody CreditRequests.Dispatch r) {
    return payments.send(id, r);
  }

  @PostMapping("/payments/{id}/reconcile")
  public Object reconcile(@PathVariable String id) {
    return payments.reconcile(id);
  }

  @PostMapping("/payments/{id}/retry")
  public Object retry(@PathVariable String id, @Valid @RequestBody CreditRequests.Dispatch r) {
    return payments.retry(id, r);
  }

  @PostMapping("/payments/{id}/resolve-simulation")
  public Object resolve(@PathVariable String id, @Valid @RequestBody CreditRequests.Resolve r) {
    return payments.resolve(id, r);
  }
}
