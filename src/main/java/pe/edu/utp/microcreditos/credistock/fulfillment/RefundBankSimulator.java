package pe.edu.utp.microcreditos.credistock.fulfillment;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import pe.edu.utp.microcreditos.credistock.*;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import pe.edu.utp.microcreditos.credistock.disbursement.*;

@Service
@Transactional(propagation = Propagation.REQUIRES_NEW)
public class RefundBankSimulator {
  public record Order(
      String entityId,
      String refundKey,
      String originalKey,
      String originalReference,
      String originalHash,
      String creditId,
      String targetPoolId,
      BigDecimal amount,
      String currency,
      LocalDate valueDate) {}

  public record Receipt(
      String eventId,
      Order order,
      String externalRef,
      String status,
      long version,
      String keyVersion,
      String authentication) {}

  final CommercialSupport s;
  final KeyRing keys;

  public RefundBankSimulator(CommercialSupport s, KeyRing keys) {
    this.s = s;
    this.keys = keys;
  }

  void staff(String entity) {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN");
    s.access.strong(i);
    if (!i.entityId().equals(entity)) throw SecurityFault.missing();
  }

  String mac(String event, Order o, String ref, String status, long version, String key) {
    byte[] derived =
        CryptoSupport.mac(keys.key("audit", key), CryptoSupport.canonical("CS-REFUND-SIM-KEY-1"));
    return Base64.getEncoder()
        .encodeToString(
            CryptoSupport.mac(
                derived,
                CryptoSupport.canonical(
                    "CS-REFUND-SIM-1", event, s.encode(o), ref, status, Long.toString(version))));
  }

  public boolean authentic(Receipt r) {
    return CryptoSupport.equal(
        r.authentication(),
        mac(r.eventId(), r.order(), r.externalRef(), r.status(), r.version(), r.keyVersion()));
  }

  Receipt receipt(Map<String, Object> r) {
    Order o = s.json.readValue((String) r.get("payload_json"), Order.class);
    require(s.hash(o).equals(r.get("payload_hash")), "Integridad del reintegro bancario inválida");
    String ref = (String) r.get("external_ref"),
        status = (String) r.get("status"),
        key = keys.active("audit");
    long v = number(r, "version");
    String event = ref + "-" + v;
    return new Receipt(event, o, ref, status, v, key, mac(event, o, ref, status, v, key));
  }

  public Receipt pay(Order o, CreditRequests.Scenario scenario) {
    staff(o.entityId());
    var original =
        s.one(
            "select * from cs_sim_bank_operation where instruction_key=? and entity_id=? for"
                + " update",
            o.originalKey(),
            o.entityId());
    var old =
        s.db.queryForList("select * from cs_sim_goods_refund where refund_key=?", o.refundKey());
    if (!old.isEmpty()) {
      require(
          old.getFirst().get("payload_hash").equals(s.hash(o)),
          "Banco: clave de reintegro con contenido distinto");
      return receipt(old.getFirst());
    }
    var transfer =
        s.json.readValue((String) original.get("payload_json"), BankSimulator.Transfer.class);
    require(
        original.get("status").equals("CONFIRMADO")
            && original.get("external_ref").equals(o.originalReference())
            && original.get("payload_hash").equals(o.originalHash())
            && o.currency().equals(transfer.currency())
            && o.creditId().equals(transfer.creditId())
            && !o.valueDate().isBefore(transfer.valueDate())
            && !o.valueDate().isAfter(today()),
        "Reintegro no corresponde al desembolso original");
    s.one("select id from cs_risk_pool where id=? and entity_id=?", o.targetPoolId(), o.entityId());
    BigDecimal used = BigDecimal.ZERO;
    for (var row :
        s.db.queryForList(
            "select payload_json from cs_sim_goods_refund where original_key=? and status in"
                + " ('PENDIENTE','CONFIRMADO')",
            o.originalKey()))
      used = used.add(s.json.readValue((String) row.get("payload_json"), Order.class).amount());
    require(
        o.amount().signum() > 0 && used.add(o.amount()).compareTo(transfer.amount()) <= 0,
        "Reintegros exceden el pago original");
    if (scenario == CreditRequests.Scenario.TIMEOUT_SIN_REGISTRO) return null;
    String status =
        scenario == CreditRequests.Scenario.RECHAZO
            ? "RECHAZADO"
            : scenario == CreditRequests.Scenario.PENDIENTE ? "PENDIENTE" : "CONFIRMADO";
    s.db.update(
        "insert into cs_sim_goods_refund values(?,?,?,?,?,?,?,0)",
        o.refundKey(),
        o.entityId(),
        o.originalKey(),
        s.encode(o),
        s.hash(o),
        "SIMREF-" + id(),
        status);
    if (scenario == CreditRequests.Scenario.RESPUESTA_PERDIDA) return null;
    return receipt(s.one("select * from cs_sim_goods_refund where refund_key=?", o.refundKey()));
  }

  public Receipt query(String key) {
    var i = s.access.current();
    staff(i.entityId());
    var rows =
        s.db.queryForList(
            "select * from cs_sim_goods_refund where refund_key=? and entity_id=?",
            key,
            i.entityId());
    return rows.isEmpty() ? null : receipt(rows.getFirst());
  }

  public Receipt resolve(String key, String status) {
    var i = s.access.current();
    staff(i.entityId());
    var row =
        s.one(
            "select * from cs_sim_goods_refund where refund_key=? and entity_id=? for update",
            key,
            i.entityId());
    require(Set.of("CONFIRMADO", "RECHAZADO").contains(status), "Estado final inválido");
    if (row.get("status").equals(status)) return receipt(row);
    require(
        row.get("status").equals("PENDIENTE"), "Un resultado bancario definitivo no se reescribe");
    s.db.update(
        "update cs_sim_goods_refund set status=?,version=version+1 where refund_key=?",
        status,
        key);
    return receipt(s.one("select * from cs_sim_goods_refund where refund_key=?", key));
  }
}
