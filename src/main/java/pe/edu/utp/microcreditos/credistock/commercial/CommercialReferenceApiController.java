package pe.edu.utp.microcreditos.credistock.commercial;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/credistock/v1/commercial/reference")
@SecurityRequirement(name = "credistockBearer")
public class CommercialReferenceApiController {
  private final CommercialReferenceCatalog catalog;
  private final CommercialReferenceMedia media;
  public CommercialReferenceApiController(CommercialReferenceCatalog catalog, CommercialReferenceMedia media) {
    this.catalog = catalog;
    this.media = media;
  }

  @GetMapping("/media/{kind}/{target}")
  public org.springframework.http.ResponseEntity<byte[]> media(@PathVariable String kind,
      @PathVariable String target, @RequestParam(defaultValue="thumb") String variant) {
    return media.read(kind,target,variant);
  }

  @GetMapping("/companies")
  public Object companies() { return catalog.directory(); }

  @GetMapping("/catalog")
  public Object products(@RequestParam(required = false) String company) { return catalog.catalog(company); }
}
