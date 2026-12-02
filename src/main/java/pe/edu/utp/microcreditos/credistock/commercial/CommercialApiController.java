package pe.edu.utp.microcreditos.credistock.commercial;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialRequests.*;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/credistock/v1/commercial")
@SecurityRequirement(name = "credistockBearer")
public class CommercialApiController {
  private final CommercialDirectory directory;
  private final CommercialOrders orders;
  private final CommercialHistory history;

  public CommercialApiController(CommercialDirectory d, CommercialOrders o, CommercialHistory h) {
    directory = d;
    orders = o;
    history = h;
  }

  @GetMapping("/context")
  public Object context() {
    return directory.context();
  }

  @GetMapping("/members")
  public Object members() {
    return directory.members();
  }

  @GetMapping("/commerces")
  public Object commerces() {
    return directory.commerces();
  }

  @GetMapping("/commerces/{id}/own-profile")
  public Object ownProfile(@PathVariable String id) {
    return directory.ownProfile(id);
  }

  @PutMapping("/commerces/{id}/own-profile")
  public Object editOwnProfile(@PathVariable String id, @Valid @RequestBody EconomicProfileEdit r) {
    return directory.editOwnProfile(id, r);
  }

  @GetMapping("/suppliers")
  public Object suppliers() {
    return directory.suppliers();
  }

  @GetMapping("/orders")
  public Object orders() {
    return orders.list();
  }

  @GetMapping("/sources")
  public Object sources() {
    return history.sources();
  }

  @PostMapping("/commerces")
  public Object createCommerceCommerce(@Valid @RequestBody Commerce r) {
    return directory.createCommerce(r);
  }

  @PostMapping("/suppliers")
  public Object createSupplierSupplier(@Valid @RequestBody Supplier r) {
    return directory.createSupplier(r);
  }

  @PostMapping("/orders")
  public Object createOrder(@Valid @RequestBody Order r) {
    return orders.create(r);
  }

  @PostMapping("/sources")
  public Object createSourceSource(@Valid @RequestBody Source r) {
    return history.createSource(r);
  }

  @PutMapping("/commerces/{id}")
  public Object editCommerce(@PathVariable String id, @Valid @RequestBody CommerceEdit r) {
    return directory.editCommerce(id, r);
  }

  @PostMapping("/commerces/{id}/validate")
  public Object validateCommerce(@PathVariable String id, @Valid @RequestBody Version r) {
    return directory.validateCommerce(id, r);
  }

  @PutMapping("/suppliers/{id}")
  public Object editSupplier(@PathVariable String id, @Valid @RequestBody SupplierEdit r) {
    return directory.editSupplier(id, r);
  }

  @PostMapping("/suppliers/{id}/account")
  public Object bank(@PathVariable String id, @Valid @RequestBody Bank r) {
    return directory.bank(id, r);
  }

  @PostMapping("/suppliers/{id}/validate")
  public Object validateSupplier(@PathVariable String id, @Valid @RequestBody ValidateSupplier r) {
    return directory.validateSupplier(id, r);
  }

  @PostMapping("/suppliers/{id}/suspend")
  public Object suspend(@PathVariable String id, @Valid @RequestBody Version r) {
    return directory.suspend(id, r);
  }

  @PostMapping("/suppliers/{id}/catalog")
  public Object createItem(@PathVariable String id, @Valid @RequestBody Catalog r) {
    return directory.createItem(id, r);
  }

  @PutMapping("/catalog/{id}")
  public Object updateItem(@PathVariable String id, @Valid @RequestBody CatalogEdit r) {
    return directory.updateItem(id, r);
  }

  @PostMapping("/orders/{id}/revisions")
  public Object revise(@PathVariable String id, @Valid @RequestBody Revise r) {
    return orders.revise(id, r);
  }

  @PostMapping("/orders/{id}/submit")
  public Object submit(@PathVariable String id, @Valid @RequestBody Command r) {
    return orders.submit(id, r);
  }

  @PostMapping("/orders/{id}/confirm")
  public Object confirm(@PathVariable String id, @Valid @RequestBody Command r) {
    return orders.confirm(id, r);
  }

  @PostMapping("/orders/{id}/reject")
  public Object reject(@PathVariable String id, @Valid @RequestBody Command r) {
    return orders.reject(id, r);
  }

  @PostMapping("/orders/{id}/contribution")
  public Object receipt(@PathVariable String id, @Valid @RequestBody Receipt r) {
    return orders.receipt(id, r);
  }

  @PostMapping("/orders/{id}/apply-receipt")
  public Object applyReceipt(@PathVariable String id, @Valid @RequestBody ApplyReceipt r) {
    return orders.applyReceipt(id, r);
  }

  @PostMapping("/orders/{id}/intents")
  public Object intent(@PathVariable String id, @Valid @RequestBody Intent r) {
    return orders.intent(id, r);
  }

  @PostMapping("/sources/{id}/imports")
  public Object ingest(@PathVariable String id, @Valid @RequestBody Import r) {
    return history.ingest(id, r);
  }

  @PostMapping("/suppliers/{id}/operators")
  public void assign(@PathVariable String id, @Valid @RequestBody Assign r) {
    directory.assign(id, r);
  }

  @DeleteMapping("/suppliers/{id}/operators/{account}")
  public void unassign(@PathVariable String id, @PathVariable String account) {
    directory.unassign(id, account);
  }

  @GetMapping("/suppliers/{id}/catalog")
  public Object catalog(@PathVariable String id) {
    return directory.catalog(id);
  }

  @GetMapping("/orders/{id}")
  public Object order(@PathVariable String id) {
    return orders.read(id);
  }

  @GetMapping("/orders/{id}/revisions/{revision}")
  public Object revision(@PathVariable String id, @PathVariable long revision) {
    return orders.readRevision(id, revision);
  }

  @PostMapping("/sources/{id}/suspend")
  public void suspendSource(@PathVariable String id) {
    history.suspendSource(id);
  }

  @GetMapping("/imports/{id}")
  public Object batch(@PathVariable String id) {
    return history.batch(id);
  }

  @GetMapping("/commerces/{id}/history")
  public Object history(
      @PathVariable String id, @RequestParam LocalDate from, @RequestParam LocalDate until) {
    return history.history(id, from, until);
  }
}
