package pe.edu.utp.microcreditos.credistock.commercial;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialReferenceLinkRequests.*;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/credistock/v1/commercial/reference/links")
@SecurityRequirement(name="credistockBearer")
public class CommercialReferenceLinkApiController {
  private final CommercialReferenceLinks links;
  public CommercialReferenceLinkApiController(CommercialReferenceLinks links) { this.links=links; }

  @GetMapping
  public Object list() { return links.links(); }

  @PostMapping("/suppliers")
  public Object supplier(@Valid @RequestBody SupplierLink request) { return links.linkSupplier(request); }

  @PostMapping("/items")
  public Object item(@Valid @RequestBody ItemLink request) { return links.linkItem(request); }
}
