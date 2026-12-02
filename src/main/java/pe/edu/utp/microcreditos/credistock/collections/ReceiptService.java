package pe.edu.utp.microcreditos.credistock.collections;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.*;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import pe.edu.utp.microcreditos.credistock.servicing.ServicingService;

/** B09B1 registers evidence only. No debt, allocation, cash availability or closure is changed. */
@Service
@Transactional
public class ReceiptService {
  static final String ZERO = "0".repeat(64);

  public record BankFact(
      String reference,
      BigDecimal amount,
      String currency,
      LocalDate valueDate,
      String state,
      String payerReference,
      boolean thirdParty,
      String reason) {}

  public record Observation(BigDecimal amount, String currency, LocalDate valueDate) {}

  public record Match(String noticeId, String bankHash, String servicingId) {}

  final CommercialSupport s;
  final ServicingService servicing;

  public ReceiptService(CommercialSupport s, ServicingService servicing) {
    this.s = s;
    this.servicing = servicing;
  }

  Identity admin() {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN");
    s.access.strong(i);
    return i;
  }

  String anchor(String id, String hash) {
    return id
        + "_"
        + Base64.getUrlEncoder().withoutPadding().encodeToString(HexFormat.of().parseHex(hash));
  }

  <T> T data(Map<String, Object> e, Class<T> type) {
    return s.json.readValue((String) e.get("payload_json"), type);
  }

  String digest(Map<String, Object> e) {
    var values = new ArrayList<String>();
    values.add("CS-RECEIPT-EVENT-1");
    for (var f :
        List.of(
            "id",
            "entity_id",
            "sequence_no",
            "kind",
            "bank_ref",
            "servicing_id",
            "payload_json",
            "request_key",
            "request_hash",
            "actor_id",
            "created_at",
            "previous_hash")) values.add(Objects.toString(e.get(f), ""));
    return CryptoSupport.hash(
        Base64.getEncoder().encodeToString(CryptoSupport.canonical(values.toArray(String[]::new))));
  }

  // Numeric equality is deliberate: JSON member order and 100 vs 100.00 are not financial
  // differences.
  static boolean same(Observation a, Observation b) {
    return a.amount().compareTo(b.amount()) == 0
        && a.currency().equals(b.currency())
        && a.valueDate().equals(b.valueDate());
  }

  Observation observation(BankFact b) {
    return new Observation(b.amount(), b.currency(), b.valueDate());
  }

  class Journal {
    final Identity identity;
    final List<Map<String, Object>> events;
    long version;
    String last;

    Journal(Identity i) {
      identity = i;
      require(s.audit.verify(i.entityId(), s.audit.checkpoint(i.entityId())), "Auditoría inválida");
      var heads =
          s.db.queryForList(
              "select * from cs_receipt_stream where entity_id=? for update", i.entityId());
      events =
          s.db.queryForList(
              "select * from cs_receipt_event where entity_id=? order by sequence_no",
              i.entityId());
      version = 0;
      last = ZERO;
      for (var e : events) {
        require(
            ++version == number(e, "sequence_no")
                && last.equals(e.get("previous_hash"))
                && digest(e).equals(e.get("event_hash")),
            "Historial de abonos alterado");
        last = (String) e.get("event_hash");
        require(
            s.db.queryForObject(
                    "select count(*) from cs_audit_event where entity_id=? and"
                        + " action_name='RECEIPT_EVENT' and resource_id=?",
                    Integer.class,
                    i.entityId(),
                    anchor((String) e.get("id"), last))
                == 1,
            "Abono sin evidencia autenticada");
      }
      require(
          version
              == s.db.queryForObject(
                  "select count(*) from cs_audit_event where entity_id=? and"
                      + " action_name='RECEIPT_EVENT'",
                  Long.class,
                  i.entityId()),
          "Historial de abonos truncado");
      require(
          heads.isEmpty()
              ? version == 0
              : number(heads.getFirst(), "version") == version
                  && last.equals(heads.getFirst().get("last_hash")),
          "Cabecera de abonos inconsistente");
    }

    List<Map<String, Object>> rows(String kind, String ref) {
      return events.stream()
          .filter(
              e ->
                  (kind == null || kind.equals(e.get("kind")))
                      && (ref == null || ref.equals(e.get("bank_ref"))))
          .toList();
    }

    Map<String, Object> latest(String kind, String ref) {
      var found = rows(kind, ref);
      return found.isEmpty() ? null : found.getLast();
    }

    Map<String, Object> need(String kind, String ref) {
      var row = latest(kind, ref);
      if (row == null) throw SecurityFault.missing();
      return row;
    }

    String fingerprint(String purpose, Object q) {
      return s.hash(List.of(identity.accountId(), purpose, q));
    }

    boolean prior(String key, String purpose, Object q) {
      var found =
          events.stream().filter(e -> key.equals(e.get("request_key"))).findFirst().orElse(null);
      if (found == null) return false;
      require(
          found.get("request_hash").equals(fingerprint(purpose, q)),
          "Clave repetida con otro contenido, operación o actor");
      return true;
    }

    void append(
        String kind,
        String ref,
        String servicingId,
        String key,
        String purpose,
        Object q,
        Object payload) {
      if (s.db.queryForObject(
              "select count(*) from cs_receipt_stream where entity_id=?",
              Integer.class,
              identity.entityId())
          == 0)
        s.db.update("insert into cs_receipt_stream values(?,0,?)", identity.entityId(), ZERO);
      String eventId = id();
      s.db.update(
          "insert into cs_receipt_event values(?,?,?,?,?,?,?,?,?,?,?,?,?)",
          eventId,
          identity.entityId(),
          ++version,
          kind,
          ref,
          servicingId,
          s.encode(payload),
          key,
          fingerprint(purpose, q),
          identity.accountId(),
          now(),
          last,
          ZERO);
      var e = s.one("select * from cs_receipt_event where id=?", eventId);
      last = digest(e);
      s.db.update("update cs_receipt_event set event_hash=? where id=?", last, eventId);
      e.put("event_hash", last);
      s.db.update(
          "update cs_receipt_stream set version=?,last_hash=? where entity_id=?",
          version,
          last,
          identity.entityId());
      s.audit.append(
          identity.entityId(), identity.accountId(), "RECEIPT_EVENT", anchor(eventId, last));
      events.add(e);
    }
  }

  public Map<String, Object> bank(ReceiptRequests.Bank q) {
    var i = admin();
    var j = new Journal(i);
    var normalized =
        new ReceiptRequests.Bank(
            q.bankRef(),
            money(q.amount()),
            q.currency(),
            q.valueDate(),
            q.state(),
            q.payerReference(),
            q.thirdParty(),
            q.requestKey());
    if (j.prior(q.requestKey(), "BANK", normalized)) return view(j, q.bankRef());
    var proposed =
        new BankFact(
            q.bankRef(),
            money(q.amount()),
            q.currency(),
            q.valueDate(),
            q.state(),
            q.payerReference(),
            q.thirdParty(),
            "SIM-ALTA-BANCARIA");
    var existing = j.latest("BANK", q.bankRef());
    if (existing != null) {
      var original = data(j.rows("BANK", q.bankRef()).getFirst(), BankFact.class);
      require(
          s.hash(original).equals(s.hash(proposed)),
          "Referencia bancaria existente con otros datos; no se sobrescribe");
      j.append(
          "BANK_DUPLICATE",
          q.bankRef(),
          "",
          q.requestKey(),
          "BANK",
          normalized,
          Map.of("originalId", j.rows("BANK", q.bankRef()).getFirst().get("id")));
    } else j.append("BANK", q.bankRef(), "", q.requestKey(), "BANK", normalized, proposed);
    return view(j, q.bankRef());
  }

  public Map<String, Object> resolve(ReceiptRequests.Resolve q) {
    var j = new Journal(admin());
    if (j.prior(q.requestKey(), "RESOLVE", q)) return view(j, q.bankRef());
    var e = j.need("BANK", q.bankRef());
    var b = data(e, BankFact.class);
    require(
        e.get("event_hash").equals(q.bankHash()), "La fuente bancaria cambió; vuelva a consultar");
    require(b.state().equals("PENDIENTE"), "No se sobrescribe un resultado bancario definitivo");
    j.append(
        "BANK",
        q.bankRef(),
        "",
        q.requestKey(),
        "RESOLVE",
        q,
        new BankFact(
            b.reference(),
            b.amount(),
            b.currency(),
            b.valueDate(),
            q.state(),
            b.payerReference(),
            b.thirdParty(),
            q.reason()));
    return view(j, q.bankRef());
  }

  public Map<String, Object> notice(ReceiptRequests.Notice q) {
    var j = new Journal(admin());
    var normalized =
        new ReceiptRequests.Notice(
            q.bankRef(), money(q.amount()), q.currency(), q.valueDate(), q.requestKey());
    if (j.prior(q.requestKey(), "NOTICE", normalized)) return view(j, q.bankRef());
    var value = new Observation(money(q.amount()), q.currency(), q.valueDate());
    var duplicate =
        j.rows("NOTICE", q.bankRef()).stream()
            .filter(e -> same(data(e, Observation.class), value))
            .findFirst()
            .orElse(null);
    if (duplicate == null)
      j.append("NOTICE", q.bankRef(), "", q.requestKey(), "NOTICE", normalized, value);
    else
      j.append(
          "NOTICE_DUPLICATE",
          q.bankRef(),
          "",
          q.requestKey(),
          "NOTICE",
          normalized,
          Map.of("noticeId", duplicate.get("id")));
    return view(j, q.bankRef());
  }

  public Map<String, Object> reconcile(ReceiptRequests.Reconcile q) {
    var i = admin();
    String account = q.servicingId() == null ? "" : q.servicingId().trim();
    // Preserve B07/B08 -> audit -> receipt lock order. Bank-only commands never acquire goods
    // later.
    if (!account.isEmpty()) {
      var a = servicing.get(account);
      require(
          a.get("status").equals("ACTIVA_SIMULACION"),
          "Primero acepte el seguimiento B09A del crédito");
    }
    var j = new Journal(i);
    var normalized =
        new ReceiptRequests.Reconcile(
            q.bankRef(), q.bankHash(), q.noticeId(), account, q.requestKey());
    if (j.prior(q.requestKey(), "RECONCILE", normalized)) return view(j, q.bankRef());
    var e = j.need("BANK", q.bankRef());
    var bank = data(e, BankFact.class);
    require(
        bank.state().equals("CONFIRMADO") && e.get("event_hash").equals(q.bankHash()),
        "Se requiere un abono confirmado y su huella vigente");
    var notice =
        j.rows("NOTICE", q.bankRef()).stream()
            .filter(n -> n.get("id").equals(q.noticeId()))
            .findFirst()
            .orElseThrow(SecurityFault::missing);
    require(
        same(observation(bank), data(notice, Observation.class)),
        "Importe, moneda o fecha del aviso no coinciden con la fuente bancaria");
    var old = j.latest("MATCH", q.bankRef());
    if (old != null) {
      String previous = data(old, Match.class).servicingId();
      require(
          previous.isEmpty() || previous.equals(account),
          "Abono ya identificado: reasignación y correcciones requieren la siguiente etapa");
    }
    j.append(
        "MATCH",
        q.bankRef(),
        account,
        q.requestKey(),
        "RECONCILE",
        normalized,
        new Match(q.noticeId(), q.bankHash(), account));
    return view(j, q.bankRef());
  }

  public List<Map<String, Object>> list() {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN", "AUDITOR");
    var j = new Journal(i);
    return j.events.stream()
        .map(e -> (String) e.get("bank_ref"))
        .distinct()
        .map(ref -> view(j, ref))
        .toList();
  }

  public Map<String, Object> get(String ref) {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN", "AUDITOR");
    return view(new Journal(i), ref);
  }

  public List<Map<String, Object>> forAccount(String id) {
    var i = s.access.current();
    servicing.get(id);
    var j = new Journal(i);
    return j.rows("MATCH", null).stream()
        .map(e -> (String) e.get("bank_ref"))
        .distinct()
        .filter(ref -> data(j.need("MATCH", ref), Match.class).servicingId().equals(id))
        .map(ref -> view(j, ref))
        .toList();
  }

  Map<String, Object> view(Journal j, String ref) {
    var history = j.rows(null, ref);
    if (history.isEmpty()) throw SecurityFault.missing();
    var e = j.latest("BANK", ref);
    var bank = e == null ? null : data(e, BankFact.class);
    var notices = j.rows("NOTICE", ref);
    var matchEvent = j.latest("MATCH", ref);
    var match = matchEvent == null ? null : data(matchEvent, Match.class);
    String status;
    if (bank == null) status = "AVISO_SIN_FUENTE";
    else if (bank.state().equals("PENDIENTE")) status = "PENDIENTE_BANCO";
    else if (bank.state().equals("RECHAZADO")) status = "RECHAZADO_BANCO";
    else if (notices.isEmpty()) status = "ABONO_SIN_AVISO";
    else if (match != null)
      status =
          match.servicingId().isEmpty() ? "CONCILIADO_NO_IDENTIFICADO" : "CONCILIADO_IDENTIFICADO";
    else if (notices.stream().noneMatch(n -> same(data(n, Observation.class), observation(bank))))
      status = "DATOS_NO_COINCIDEN";
    else status = "PENDIENTE_CONCILIACION";
    var result = new LinkedHashMap<String, Object>();
    result.put("bankRef", ref);
    result.put("status", status);
    result.put("bank", bank);
    result.put("bankHash", e == null ? null : e.get("event_hash"));
    result.put("match", match);
    BigDecimal applied = new BigDecimal("0.00");
    BigDecimal unapplied = bank != null && bank.state().equals("CONFIRMADO") ? bank.amount() : new BigDecimal("0.00");
    if (bank != null && bank.state().equals("CONFIRMADO")) {
        var apps = s.db.queryForList("select applied from cs_payment_application where entity_id=? and receipt_ref=? and reversed=false", s.access.current().entityId(), ref);
        for (var app : apps) {
            BigDecimal amt = (BigDecimal) app.get("applied");
            if (amt != null) applied = applied.add(amt);
        }
        unapplied = unapplied.subtract(applied);
        if (unapplied.signum() < 0) unapplied = new BigDecimal("0.00");
    }
    
    if (status.equals("CONCILIADO_IDENTIFICADO")) {
        if (unapplied.signum() == 0 && applied.signum() > 0) {
            status = "APLICADO_TOTAL";
        } else if (applied.signum() > 0) {
            status = "APLICADO_PARCIAL";
        }
    }
    
    result.put("status", status); // update status
    result.put("applied", applied);
    result.put("confirmedUnapplied", unapplied);
    result.put("noticeCount", notices.size());
    result.put("duplicateNoticeCount", j.rows("NOTICE_DUPLICATE", ref).size());
    result.put(
        "notices",
        notices.stream()
            .map(
                n ->
                    Map.of(
                        "id",
                        n.get("id"),
                        "observation",
                        data(n, Observation.class),
                        "matchesBank",
                        bank != null
                            && bank.state().equals("CONFIRMADO")
                            && same(data(n, Observation.class), observation(bank))))
            .toList());
    result.put("history", s.lower(history));
    result.put(
        "notice",
        "B09B1: recibir y conciliar no amortiza capital, interés ni mora. Todo abono confirmado"
            + " permanece sin imputar; aplicación, consentimiento de terceros y corrección de fecha"
            + " se completan en B09B2.");
    return result;
  }
}
