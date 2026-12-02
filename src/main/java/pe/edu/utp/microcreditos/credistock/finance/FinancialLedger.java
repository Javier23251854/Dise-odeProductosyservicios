package pe.edu.utp.microcreditos.credistock.finance;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.*;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;

@Service
@Transactional
public class FinancialLedger {
  private final CommercialSupport s;
  private final FinancialService finance;
  private static final String GENESIS = "0".repeat(64);

  public FinancialLedger(CommercialSupport s, FinancialService finance) {
    this.s = s;
    this.finance = finance;
  }

  private Identity writer() {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN");
    s.access.strong(i);
    return i;
  }

  public Map<String, Object> open(String simulation) {
    var i = writer();
    finance.row(i, simulation);
    // Serialize different administrators opening the same book.
    s.one(
        "select id from cs_fin_simulation where id=? and entity_id=? for update",
        simulation,
        i.entityId());
    var found =
        s.db.queryForList(
            "select id from cs_fin_book where simulation_id=? and entity_id=?",
            simulation,
            i.entityId());
    if (!found.isEmpty()) return view(i, (String) found.getFirst().get("id"), null);
    String id = id();
    s.db.update(
        "insert into cs_fin_book values(?,?,?,'SIMULACION','PEN',0,?,?,?)",
        id,
        i.entityId(),
        simulation,
        GENESIS,
        i.accountId(),
        now());
    s.audit.append(i.entityId(), i.accountId(), "FIN_BOOK_OPEN", id);
    return view(i, id, null);
  }

  private Map<String, Object> book(Identity i, String id) {
    var b =
        s.one("select * from cs_fin_book where id=? and entity_id=? for update", id, i.entityId());
    finance.row(i, (String) b.get("simulation_id"));
    return b;
  }

  private List<Map<String, Object>> entries(Identity i, String id) {
    return s.db.queryForList(
        "select * from cs_fin_entry where book_id=? and entity_id=? order by sequence_no",
        id,
        i.entityId());
  }

  private String digest(Map<String, Object> e) {
    String[] keys = {
      "id",
      "book_id",
      "entity_id",
      "sequence_no",
      "component",
      "delta",
      "value_date",
      "reference",
      "reversal_of",
      "request_key",
      "request_hash",
      "previous_hash",
      "created_by",
      "created_at"
    };
    var fields = new ArrayList<String>();
    fields.add("CS-FIN-ENTRY-1");
    for (var k : keys) fields.add(e.get(k) == null ? "" : e.get(k).toString());
    return CryptoSupport.hash(
        Base64.getEncoder().encodeToString(CryptoSupport.canonical(fields.toArray(String[]::new))));
  }

  private EnumMap<FinancialRequests.Component, BigDecimal> balances() {
    var values =
        new EnumMap<FinancialRequests.Component, BigDecimal>(FinancialRequests.Component.class);
    for (var c : FinancialRequests.Component.values()) values.put(c, new BigDecimal("0.00"));
    return values;
  }

  private String anchor(String bookId, String hash) {
    return bookId
        + "_"
        + Base64.getUrlEncoder().withoutPadding().encodeToString(HexFormat.of().parseHex(hash));
  }

  private void verify(Identity i, Map<String, Object> b, List<Map<String, Object>> entries) {
    long seq = 0;
    String hash = GENESIS;
    var totals = balances();
    LocalDate last = null;
    for (var e : entries) {
      require(
          ++seq == number(e, "sequence_no")
              && hash.equals(e.get("previous_hash"))
              && digest(e).equals(e.get("entry_hash")),
          "Integridad del libro inválida");
      var component = FinancialRequests.Component.valueOf((String) e.get("component"));
      totals.put(component, totals.get(component).add(decimal(e, "delta")));
      var date = ((java.sql.Date) e.get("value_date")).toLocalDate();
      require(
          totals.get(component).signum() >= 0 && (last == null || !date.isBefore(last)),
          "Secuencia de saldos o fechas inválida");
      last = date;
      require(
          s.db.queryForObject(
                  "select count(*) from cs_audit_event where entity_id=? and"
                      + " action_name='FIN_ENTRY' and resource_id=?",
                  Integer.class,
                  i.entityId(),
                  anchor((String) b.get("id"), (String) e.get("entry_hash")))
              == 1,
          "Anclaje de auditoría faltante");
      hash = (String) e.get("entry_hash");
    }
    require(
        s.db.queryForObject(
                "select count(*) from cs_audit_event where entity_id=? and action_name='FIN_ENTRY'"
                    + " and resource_id like ?",
                Long.class,
                i.entityId(),
                b.get("id") + "_%")
            == seq,
        "Se detectó truncamiento del libro frente a auditoría");
    require(
        seq == number(b, "sequence_no") && hash.equals(b.get("last_hash")),
        "Cabecera del libro inconsistente");
    require(
        s.audit.verify(i.entityId(), s.audit.checkpoint(i.entityId())),
        "Autenticidad de auditoría inválida");
  }

  public Map<String, Object> get(String id, LocalDate asOf) {
    return view(s.access.current(), id, asOf);
  }

  private Map<String, Object> view(Identity i, String id, LocalDate asOf) {
    var b = book(i, id);
    var all = entries(i, id);
    verify(i, b, all);
    var totals = balances();
    var result = new ArrayList<Map<String, Object>>();
    for (var e : all)
      if (asOf == null || !((java.sql.Date) e.get("value_date")).toLocalDate().isAfter(asOf)) {
        var component = FinancialRequests.Component.valueOf((String) e.get("component"));
        totals.put(component, totals.get(component).add(decimal(e, "delta")));
        var display = s.lower(e);
        display.put("value_date", ((java.sql.Date) e.get("value_date")).toLocalDate().toString());
        display.put("balance_after", new EnumMap<>(totals));
        result.add(display);
      }
    var response = new LinkedHashMap<String, Object>();
    response.put("book", s.lower(b));
    response.put("asOf", asOf);
    response.put("openingBalance", new BigDecimal("0.00"));
    response.put("balances", totals);
    response.put(
        "closingBalance", totals.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add));
    response.put("entries", result);
    response.put("integrity", "HASH_CHAIN_AND_AUDIT_VERIFIED");
    response.put(
        "notice",
        "Libro auxiliar de SIMULACION; sin obligación exigible ni devengo automático. No sustituye"
            + " libros del acreedor.");
    return response;
  }

  public Map<String, Object> post(String bookId, FinancialRequests.Entry input) {
    var i = writer();
    var b = book(i, bookId);
    return append(i, b, input, null, s.hash(input));
  }

  public Map<String, Object> reverse(
      String bookId, String entryId, FinancialRequests.Reversal input) {
    var i = writer();
    var b = book(i, bookId);
    var original =
        s.one(
            "select * from cs_fin_entry where id=? and book_id=? and entity_id=?",
            entryId,
            bookId,
            i.entityId());
    require(original.get("reversal_of") == null, "No se revierte otro reverso");
    BigDecimal amount = FinancialEngine.amount(input.amount(), true);
    var entry =
        new FinancialRequests.Entry(
            FinancialRequests.Component.valueOf((String) original.get("component")),
            decimal(original, "delta").signum() > 0 ? amount.negate() : amount,
            input.valueDate(),
            input.reference(),
            input.requestKey());
    return append(i, b, entry, entryId, s.hash(List.of("REVERSAL", entryId, input)));
  }

  private Map<String, Object> append(
      Identity i,
      Map<String, Object> b,
      FinancialRequests.Entry input,
      String reversal,
      String requestHash) {
    String bookId = (String) b.get("id");
    var all = entries(i, bookId);
    verify(i, b, all);
    for (var e : all)
      if (e.get("request_key").equals(input.requestKey())) {
        require(
            requestHash.equals(e.get("request_hash")),
            "Clave de movimiento reutilizada con otro contenido");
        return view(i, bookId, null);
      }
    require(all.size() < 1000, "Máximo 1000 movimientos por libro de demostración");
    require(input.delta() != null && input.delta().signum() != 0, "Movimiento cero no permitido");
    FinancialEngine.amount(input.delta().abs(), true);
    var sim = finance.row(i, (String) b.get("simulation_id"));
    var terms = s.json.readValue((String) sim.get("input_json"), FinancialEngine.Terms.class);
    require(
        !input.valueDate().isBefore(terms.startDate())
            && !input.valueDate().isAfter(terms.startDate().plusDays(3653)),
        "Fecha valor fuera del horizonte de la simulación");
    if (!all.isEmpty())
      require(
          !input
              .valueDate()
              .isBefore(((java.sql.Date) all.getLast().get("value_date")).toLocalDate()),
          "No se insertan movimientos retroactivos; use reverso con fecha valor actual");
    BigDecimal balance =
        all.stream()
            .filter(e -> e.get("component").equals(input.component().name()))
            .map(e -> decimal(e, "delta"))
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    require(
        balance.add(input.delta()).signum() >= 0,
        "El movimiento dejaría saldo negativo en su componente");
    if (reversal != null) {
      var original =
          all.stream()
              .filter(e -> e.get("id").equals(reversal))
              .findFirst()
              .orElseThrow(SecurityFault::missing);
      BigDecimal used =
          all.stream()
              .filter(e -> reversal.equals(e.get("reversal_of")))
              .map(e -> decimal(e, "delta").abs())
              .reduce(BigDecimal.ZERO, BigDecimal::add);
      require(
          used.add(input.delta().abs()).compareTo(decimal(original, "delta").abs()) <= 0,
          "Importe superior al todavía reversible");
    }
    long seq = number(b, "sequence_no") + 1;
    var e = new LinkedHashMap<String, Object>();
    e.put("id", id());
    e.put("book_id", bookId);
    e.put("entity_id", i.entityId());
    e.put("sequence_no", seq);
    e.put("component", input.component().name());
    e.put("delta", money(input.delta()));
    e.put("value_date", java.sql.Date.valueOf(input.valueDate()));
    e.put("reference", input.reference());
    e.put("reversal_of", reversal);
    e.put("request_key", input.requestKey());
    e.put("request_hash", requestHash);
    e.put("previous_hash", b.get("last_hash"));
    e.put("created_by", i.accountId());
    e.put("created_at", now());
    String hash = digest(e);
    s.db.update(
        "insert into"
            + " cs_fin_entry(id,book_id,entity_id,sequence_no,component,delta,value_date,reference,reversal_of,request_key,request_hash,previous_hash,created_by,created_at,entry_hash)"
            + " values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
        e.get("id"),
        bookId,
        i.entityId(),
        seq,
        input.component().name(),
        money(input.delta()),
        input.valueDate(),
        input.reference(),
        reversal,
        input.requestKey(),
        requestHash,
        b.get("last_hash"),
        i.accountId(),
        e.get("created_at"),
        hash);
    s.db.update(
        "update cs_fin_book set sequence_no=?,last_hash=? where id=? and entity_id=?",
        seq,
        hash,
        bookId,
        i.entityId());
    s.audit.append(i.entityId(), i.accountId(), "FIN_ENTRY", anchor(bookId, hash));
    return view(i, bookId, null);
  }
}
