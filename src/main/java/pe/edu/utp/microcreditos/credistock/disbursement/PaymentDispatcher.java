package pe.edu.utp.microcreditos.credistock.disbursement;

import java.util.Map;
import org.springframework.stereotype.Service;

/** Deliberately no encompassing transaction: outbox, bank and receipt commit independently. */
@Service
public class PaymentDispatcher {
  final CreditService credit;
  final BankSimulator bank;

  public PaymentDispatcher(CreditService c, BankSimulator b) {
    credit = c;
    bank = b;
  }

  public Map<String, Object> send(String id, CreditRequests.Dispatch request) {
    var t = credit.prepare(id, false, false);
    if (t == null) return credit.get(credit.offerForPayment(id));
    return credit.receive(id, bank.pay(t, request.scenario()));
  }

  public Map<String, Object> reconcile(String id) {
    return credit.receive(id, bank.query(credit.instruction(id)));
  }

  public Map<String, Object> retry(String id, CreditRequests.Dispatch request) {
    var found = bank.query(credit.instruction(id));
    if (found != null) return credit.receive(id, found);
    var t = credit.prepare(id, true, true);
    return credit.receive(id, bank.pay(t, request.scenario()));
  }

  public Map<String, Object> resolve(String id, CreditRequests.Resolve request) {
    return credit.receive(id, bank.resolve(credit.instruction(id), request.status()));
  }
}
