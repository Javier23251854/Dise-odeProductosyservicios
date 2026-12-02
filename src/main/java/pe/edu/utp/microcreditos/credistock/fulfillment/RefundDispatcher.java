package pe.edu.utp.microcreditos.credistock.fulfillment;

import java.util.Map;
import org.springframework.stereotype.Service;
import pe.edu.utp.microcreditos.credistock.disbursement.CreditRequests;

@Service
public class RefundDispatcher {
  final FulfillmentService goods;
  final RefundBankSimulator bank;

  public RefundDispatcher(FulfillmentService g, RefundBankSimulator b) {
    goods = g;
    bank = b;
  }

  public Map<String, Object> send(String id, CreditRequests.Dispatch q) {
    var packet = goods.prepareRefund(id, false, false);
    return packet == null
        ? goods.get(goods.refundCase(id))
        : goods.receiveRefund(id, bank.pay(packet, q.scenario()));
  }

  public Map<String, Object> reconcile(String id) {
    goods.refundCase(id);
    return goods.receiveRefund(id, bank.query(id));
  }

  public Map<String, Object> retry(String id, CreditRequests.Dispatch q) {
    goods.refundCase(id);
    var receipt = bank.query(id);
    if (receipt != null) return goods.receiveRefund(id, receipt);
    var packet = goods.prepareRefund(id, true, true);
    return goods.receiveRefund(id, bank.pay(packet, q.scenario()));
  }

  public Map<String, Object> resolve(String id, CreditRequests.Resolve q) {
    goods.refundCase(id);
    return goods.receiveRefund(id, bank.resolve(id, q.status()));
  }
}
