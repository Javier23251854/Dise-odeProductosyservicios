package pe.edu.utp.microcreditos.credistock.conditional;

import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.*;

/** Opt-in Modelo A; legacy /origination and /fulfillment endpoints remain unchanged. */
@RestController
@RequestMapping("/api/credistock/v1")
public class ConditionalApiController {
  private final ConditionalCommitmentService commitments;
  private final ConditionalGoodsService goods;
  private final ConditionalFundingService allocations;
  private final ConditionalTrancheBankService bank;
  private final ConditionalTrancheCreditService credits;
  private final ConditionalTrancheRefundService refunds;
  private final ConditionalReadService reads;

  public ConditionalApiController(ConditionalCommitmentService commitments,
      ConditionalGoodsService goods,ConditionalFundingService allocations,
      ConditionalTrancheBankService bank,ConditionalTrancheCreditService credits,
      ConditionalTrancheRefundService refunds,
      ConditionalReadService reads) {
    this.commitments=commitments;this.goods=goods;this.allocations=allocations;
    this.bank=bank;this.credits=credits;this.refunds=refunds;this.reads=reads;
  }

  @GetMapping("/conditional-commitments")
  public Object list(){return reads.list();}
  @PostMapping("/conditional-commitments")
  public Object propose(@Valid @RequestBody ConditionalRequests.Propose request){return commitments.propose(request);}
  @GetMapping("/conditional-commitments/{id}")
  public Object summary(@PathVariable String id){return reads.summary(id);}
  @PostMapping("/conditional-commitments/{id}/accept")
  public Object accept(@PathVariable String id,@Valid @RequestBody ConditionalRequests.Accept request){return commitments.accept(id,request);}
  @PostMapping("/conditional-commitments/{id}/authorize")
  public Object authorize(@PathVariable String id,@Valid @RequestBody ConditionalRequests.Command request){return commitments.authorize(id,request);}
  @PostMapping("/conditional-commitments/{id}/cancel")
  public Object cancel(@PathVariable String id,@Valid @RequestBody ConditionalRequests.Command request){return commitments.cancelUnfundedRemainder(id,request);}
  @PostMapping("/conditional-commitments/{id}/expire")
  public Object expire(@PathVariable String id,@Valid @RequestBody ConditionalRequests.Command request){return commitments.expire(id,request);}
  @PostMapping("/conditional-commitments/{id}/close-remainder")
  public Object close(@PathVariable String id,@Valid @RequestBody ConditionalRequests.Command request){return commitments.closeUnfundedRemainder(id,request);}
  @PostMapping("/conditional-commitments/{id}/goods-cases")
  public Object openGoods(@PathVariable String id,@Valid @RequestBody ConditionalRequests.GoodsOpen request){return goods.open(id,request);}
  @PostMapping("/conditional-commitments/{id}/funding-allocations")
  public Object allocate(@PathVariable String id,@Valid @RequestBody ConditionalRequests.Allocate request){return allocations.allocate(id,request);}
  @GetMapping("/conditional-goods-cases/{id}")
  public Object goods(@PathVariable String id){return goods.get(id);}
  @GetMapping("/conditional-goods-cases/{id}/events")
  public Object events(@PathVariable String id){return reads.goodsEvents(id);}
  @PostMapping("/conditional-goods-cases/{id}/movements")
  public Object movement(@PathVariable String id,@Valid @RequestBody ConditionalRequests.GoodsMovement request){return goods.movement(id,request);}
  @GetMapping("/conditional-tranches/{id}")
  public Object tranche(@PathVariable String id){return allocations.tranche(id);}
  @PostMapping("/conditional-tranches/{id}/authorize")
  public Object authorizeTranche(@PathVariable String id,@Valid @RequestBody ConditionalRequests.TrancheCommand request){return bank.authorize(id,request);}
  @PostMapping("/conditional-tranches/{id}/send-simulated")
  public Object dispatchTranche(@PathVariable String id,@Valid @RequestBody ConditionalRequests.TrancheCommand request){return bank.dispatch(id,request);}
  @PostMapping("/conditional-tranches/{id}/cancel-before-send")
  public Object cancelTranche(@PathVariable String id,@Valid @RequestBody ConditionalRequests.TrancheCommand request){return bank.cancelBeforeSend(id,request);}
  // Never accept a bank outcome from a supplier or commerce user: bank.receive enforces
  // ENTIDAD_ADMIN + MFA and validates simulator instruction payload/reference/hash.
  @PostMapping("/conditional-tranches/{id}/resolve-simulation")
  public Object resolveTranche(@PathVariable String id,@Valid @RequestBody ConditionalRequests.SimulatedBankReceipt request){return bank.receive(id,request);}
  @GetMapping("/conditional-credits/{id}/position")
  public Object position(@PathVariable String id,@RequestParam(required=false) LocalDate asOf){return credits.position(id,asOf==null?LocalDate.now(java.time.ZoneOffset.UTC):asOf);}
  @GetMapping("/conditional-credits/{id}/payment-version")
  public Object paymentVersion(@PathVariable String id){return credits.paymentVersion(id);}
  @PostMapping("/conditional-credits/{id}/payments-simulated")
  public Object pay(@PathVariable String id,@Valid @RequestBody ConditionalRequests.TranchePayment request){return credits.pay(id,request);}
  @PostMapping("/conditional-credits/{id}/disputes")
  public Object openDispute(@PathVariable String id,@Valid @RequestBody ConditionalRequests.TrancheDispute request){return refunds.openDispute(id,request);}
  @GetMapping("/conditional-credits/{id}/disputes")
  public Object disputes(@PathVariable String id){return refunds.disputes(id);}
  @GetMapping("/conditional-disputes/{id}/supplier-refund")
  public Object supplierRefund(@PathVariable String id){return refunds.supplierRefund(id);}
  @GetMapping("/conditional-supplier-refunds/{id}/outbox")
  public Object refundOutbox(@PathVariable String id){return refunds.refundOutbox(id);}
  @PostMapping("/conditional-disputes/{id}/supplier-refunds")
  public Object registerSupplierRefund(@PathVariable String id,@Valid @RequestBody ConditionalRequests.SupplierRefund request){return refunds.registerSupplierRefund(id,request);}
  @PostMapping("/conditional-supplier-refunds/{id}/dispatch-simulated")
  public Object dispatchRefund(@PathVariable String id,@Valid @RequestBody ConditionalRequests.Command request){return refunds.dispatchRefund(id,request);}
  @PostMapping("/conditional-refund-outbox/{id}/resolve-simulation")
  public Object resolveRefund(@PathVariable String id,@Valid @RequestBody ConditionalRequests.SimulatedRefundReceipt request){return refunds.receiveRefund(id,request);}
  @GetMapping("/conditional-credits/{id}/adjustments")
  public Object adjustments(@PathVariable String id){return refunds.adjustments(id);}
}
