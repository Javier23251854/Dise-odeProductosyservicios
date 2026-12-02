package pe.edu.utp.microcreditos.credistock.servicing;

import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/credistock/v1/servicing")
public class ServicingApiController {
  final ServicingService service;

  public ServicingApiController(ServicingService service) {
    this.service = service;
  }

  @GetMapping("/candidates")
  public Object candidates() {
    return service.candidates();
  }

  @GetMapping("/accounts")
  public Object list() {
    return service.list();
  }

  @PostMapping("/accounts")
  public Object open(@Valid @RequestBody ServicingRequests.Open q) {
    return service.open(q);
  }

  @GetMapping("/accounts/{id}")
  public Object get(@PathVariable String id) {
    return service.get(id);
  }

  @PostMapping("/accounts/{id}/accept")
  public Object accept(@PathVariable String id, @Valid @RequestBody ServicingRequests.Accept q) {
    return service.accept(id, q);
  }


  @PostMapping("/accounts/{id}/upgrade-policy")
  public Object upgradePolicy(@PathVariable String id, @Valid @RequestBody ServicingRequests.UpgradePolicy q) {
    return service.upgradePolicy(id, q);
  }

  @GetMapping("/accounts/{id}/preview")
  public Object preview(@PathVariable String id, @RequestParam LocalDate asOf) {
    return service.preview(id, asOf);
  }

  @PostMapping("/accounts/{id}/reconcile")
  public Object reconcile(
      @PathVariable String id, @Valid @RequestBody ServicingRequests.Reconcile q) {
    return service.reconcile(id, q);
  }

  @PostMapping("/accounts/{id}/apply")
  public Object apply(@PathVariable String id, @Valid @RequestBody ServicingRequests.Apply q) {
    return service.apply(id, q);
  }

  @PostMapping("/accounts/{id}/close")
  public Object close(@PathVariable String id, @Valid @RequestBody ServicingRequests.Close q) {
    return service.close(id, q);
  }

  @PostMapping("/accounts/{id}/reverse")
  public Object reversePayment(@PathVariable String id, @Valid @RequestBody ServicingRequests.Reverse q) {
    return service.reversePayment(id, q);
  }

  @PostMapping("/accounts/{id}/correct-date")
  public Object correctDate(@PathVariable String id, @Valid @RequestBody ServicingRequests.CorrectDate q) {
    return service.correctDate(id, q);
  }

  @GetMapping("/accounts/{id}/payments")
  public Object payments(@PathVariable String id) {
    return service.payments(id);
  }

  @GetMapping("/accounts/{id}/schedules")
  public Object schedules(@PathVariable String id) {
    return service.schedules(id);
  }

  @GetMapping("/accounts/{id}/regularize")
  public Object regularize(@PathVariable String id) {
    return service.regularizationInfo(id);
  }
}
