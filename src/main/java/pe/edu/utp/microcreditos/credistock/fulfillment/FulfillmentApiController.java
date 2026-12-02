package pe.edu.utp.microcreditos.credistock.fulfillment;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import pe.edu.utp.microcreditos.credistock.disbursement.CreditRequests;

@RestController
@RequestMapping("/api/credistock/v1/fulfillment")
public class FulfillmentApiController {
  final FulfillmentService goods;
  final RefundDispatcher refunds;

  public FulfillmentApiController(FulfillmentService g, RefundDispatcher r) {
    goods = g;
    refunds = r;
  }

  @GetMapping("/candidates")
  public Object candidates() {
    return goods.candidates();
  }

  @GetMapping("/cases")
  public Object list() {
    return goods.list();
  }

  @PostMapping("/cases")
  public Object open(@Valid @RequestBody FulfillmentRequests.Open q) {
    return goods.open(q);
  }

  @GetMapping("/cases/{id}")
  public Object get(@PathVariable String id) {
    return goods.get(id);
  }

  @PostMapping("/cases/{id}/movements")
  public Object move(@PathVariable String id, @Valid @RequestBody FulfillmentRequests.Movement q) {
    return goods.movement(id, q);
  }

  @PostMapping("/cases/{id}/disputes")
  public Object dispute(
      @PathVariable String id, @Valid @RequestBody FulfillmentRequests.Dispute q) {
    return goods.dispute(id, q);
  }

  @PostMapping("/cases/{id}/notes")
  public Object note(@PathVariable String id, @Valid @RequestBody FulfillmentRequests.Note q) {
    return goods.note(id, q);
  }

  @PostMapping("/cases/{id}/refunds")
  public Object refund(@PathVariable String id, @Valid @RequestBody FulfillmentRequests.Refund q) {
    return goods.authorizeRefund(id, q);
  }

  @PostMapping("/cases/{id}/proposals")
  public Object propose(
      @PathVariable String id, @Valid @RequestBody FulfillmentRequests.Proposal q) {
    return goods.propose(id, q);
  }

  @PostMapping("/cases/{id}/close")
  public Object close(@PathVariable String id, @Valid @RequestBody FulfillmentRequests.Command q) {
    return goods.close(id, q);
  }

  @PostMapping("/disputes/{id}/close")
  public Object resolve(
      @PathVariable String id, @Valid @RequestBody FulfillmentRequests.Command q) {
    return goods.closeDispute(id, q);
  }

  @PostMapping("/proposals/{id}/accept")
  public Object accept(@PathVariable String id, @Valid @RequestBody FulfillmentRequests.Accept q) {
    return goods.acceptProposal(id, q);
  }

  @PostMapping("/proposals/{id}/apply")
  public Object apply(@PathVariable String id, @Valid @RequestBody FulfillmentRequests.Command q) {
    return goods.applyProposal(id, q);
  }

  @PostMapping("/proposals/{id}/cancel")
  public Object cancel(@PathVariable String id, @Valid @RequestBody FulfillmentRequests.Command q) {
    return goods.cancelProposal(id, q);
  }

  @PostMapping("/refunds/{id}/dispatch")
  public Object dispatch(@PathVariable String id, @Valid @RequestBody CreditRequests.Dispatch q) {
    return refunds.send(id, q);
  }

  @PostMapping("/refunds/{id}/reconcile")
  public Object reconcile(@PathVariable String id) {
    return refunds.reconcile(id);
  }

  @PostMapping("/refunds/{id}/retry")
  public Object retry(@PathVariable String id, @Valid @RequestBody CreditRequests.Dispatch q) {
    return refunds.retry(id, q);
  }

  @PostMapping("/refunds/{id}/resolve-simulation")
  public Object resolveRefund(
      @PathVariable String id, @Valid @RequestBody CreditRequests.Resolve q) {
    return refunds.resolve(id, q);
  }

  @PostMapping("/refunds/{id}/cancel")
  public Object cancelRefund(
      @PathVariable String id, @Valid @RequestBody FulfillmentRequests.Command q) {
    return goods.cancelRefund(id, q);
  }
}
