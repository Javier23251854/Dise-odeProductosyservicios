package pe.edu.utp.microcreditos.credistock.commercial;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialRealReviewRequests.*;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/credistock/v1/commercial/real")
@SecurityRequirement(name="credistockBearer")
public class CommercialRealReviewApiController {
  private final CommercialRealReview review;
  public CommercialRealReviewApiController(CommercialRealReview review){this.review=review;}
  @PostMapping("/commerces/{id}/review")
  public Object commerce(@PathVariable String id,@Valid @RequestBody CommerceReview r){return review.commerce(id,r);}
  @PostMapping("/suppliers/{id}/account")
  public Object account(@PathVariable String id,@Valid @RequestBody Account r){return review.account(id,r);}
  @PostMapping("/suppliers/{id}/review")
  public Object supplier(@PathVariable String id,@Valid @RequestBody SupplierReview r){return review.supplierReview(id,r);}
  @PutMapping("/items/{id}/terms")
  public Object terms(@PathVariable String id,@Valid @RequestBody ItemRefresh r){return review.refresh(id,r);}
  @PostMapping("/items/{id}/review")
  public Object item(@PathVariable String id,@Valid @RequestBody ItemReview r){return review.itemReview(id,r);}
  @PostMapping("/suppliers/{id}/operators")
  public void operator(@PathVariable String id,@Valid @RequestBody Operator r){review.operator(id,r,true);}
  @PostMapping("/suppliers/{id}/operators/revoke")
  public void revoke(@PathVariable String id,@Valid @RequestBody Operator r){review.operator(id,r,false);}
}
