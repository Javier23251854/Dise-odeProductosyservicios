package pe.edu.utp.microcreditos.credistock.disbursement;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import pe.edu.utp.microcreditos.credistock.*;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;

/** Durable fake bank. Its commit is separate from the application's receipt transaction. */
@Service
@Transactional(propagation = Propagation.REQUIRES_NEW)
public class BankSimulator {
  public record Transfer(
      String entityId,
      String instructionKey,
      String creditId,
      String orderId,
      String accountId,
      String accountDigest,
      BigDecimal amount,
      String currency,
      LocalDate valueDate,
      String contractHash) {}

  public record Receipt(
      String eventId,
      Transfer transfer,
      String externalRef,
      String status,
      long version,
      String keyVersion,
      String authentication) {}

  final CommercialSupport s;
  final KeyRing keys;

  public BankSimulator(CommercialSupport s, KeyRing keys) {
    this.s = s;
    this.keys = keys;
  }

  void staff(String entity) {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN");
    s.access.strong(i);
    if (!i.entityId().equals(entity)) throw SecurityFault.missing();
  }

  String sign(String event, Transfer t, String ref, String status, long v, String key) {
    byte[] derived =
        CryptoSupport.mac(
            keys.key("audit", key), CryptoSupport.canonical("CS-SIM-BANK-RECEIPT-KEY-1"));
    return Base64.getEncoder()
        .encodeToString(
            CryptoSupport.mac(
                derived,
                CryptoSupport.canonical(
                    "CS-SIM-BANK-RECEIPT-1", event, s.encode(t), ref, status, Long.toString(v))));
  }

  public boolean authentic(Receipt r) {
    return CryptoSupport.equal(
        r.authentication(),
        sign(r.eventId(), r.transfer(), r.externalRef(), r.status(), r.version(), r.keyVersion()));
  }

  Receipt receipt(Map<String, Object> row) {
    Transfer t = s.json.readValue((String) row.get("payload_json"), Transfer.class);
    require(s.hash(t).equals(row.get("payload_hash")), "Integridad del banco simulado inválida");
    String ref = (String) row.get("external_ref"),
        status = (String) row.get("status"),
        key = keys.active("audit");
    long version = number(row, "version");
    String event = ref + "-" + version;
    return new Receipt(
        event, t, ref, status, version, key, sign(event, t, ref, status, version, key));
  }

  public Receipt pay(Transfer t, CreditRequests.Scenario scenario) {
    staff(t.entityId());
    // A bank-side lock serializes identical instructions independently of credit locks.
    s.one("select id from cs_entity where id=? for update", t.entityId());
    var rows =
        s.db.queryForList(
            "select * from cs_sim_bank_operation where instruction_key=?", t.instructionKey());
    if (!rows.isEmpty()) {
      require(
          s.hash(t).equals(rows.getFirst().get("payload_hash")),
          "Banco: clave estable con contenido distinto");
      return receipt(rows.getFirst());
    }
    if (scenario == CreditRequests.Scenario.TIMEOUT_SIN_REGISTRO) return null;
    String status =
        scenario == CreditRequests.Scenario.RECHAZO
            ? "RECHAZADO"
            : scenario == CreditRequests.Scenario.PENDIENTE ? "PENDIENTE" : "CONFIRMADO";
    s.db.update(
        "insert into cs_sim_bank_operation values(?,?,?,?,?,?,0)",
        t.instructionKey(),
        t.entityId(),
        s.encode(t),
        s.hash(t),
        "SIMBANK-" + id(),
        status);
    if (scenario == CreditRequests.Scenario.RESPUESTA_PERDIDA) return null;
    return receipt(
        s.one("select * from cs_sim_bank_operation where instruction_key=?", t.instructionKey()));
  }

  public Receipt query(String instruction) {
    var i = s.access.current();
    staff(i.entityId());
    var rows =
        s.db.queryForList(
            "select * from cs_sim_bank_operation where instruction_key=? and entity_id=?",
            instruction,
            i.entityId());
    return rows.isEmpty() ? null : receipt(rows.getFirst());
  }

  public Receipt resolve(String instruction, String status) {
    var i = s.access.current();
    staff(i.entityId());
    var row =
        s.one(
            "select * from cs_sim_bank_operation where instruction_key=? and entity_id=? for"
                + " update",
            instruction,
            i.entityId());
    require(Set.of("CONFIRMADO", "RECHAZADO").contains(status), "Resultado final inválido");
    if (row.get("status").equals(status)) return receipt(row);
    require(row.get("status").equals("PENDIENTE"), "Resultado bancario definitivo no se reescribe");
    s.db.update(
        "update cs_sim_bank_operation set status=?,version=version+1 where instruction_key=?",
        status,
        instruction);
    return receipt(
        s.one("select * from cs_sim_bank_operation where instruction_key=?", instruction));
  }
}
