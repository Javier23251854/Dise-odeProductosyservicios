package pe.edu.utp.microcreditos.credistock.fulfillment;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.*;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import pe.edu.utp.microcreditos.credistock.disbursement.*;
import tools.jackson.databind.JsonNode;

@Service
@Transactional
public class FulfillmentService {
  public static final String POLICY = "CS-GOODS-SIM-1";

  public record Line(
      int line,
      String productId,
      String name,
      String baseUnit,
      BigDecimal ordered,
      BigDecimal gross,
      BigDecimal eligible,
      BigDecimal financed) {}

  public record Snapshot(
      String policy,
      String creditId,
      String orderId,
      long revision,
      String commerceId,
      String supplierId,
      String owner,
      BigDecimal principal,
      BigDecimal orderTotal,
      BigDecimal shipping,
      List<Line> lines,
      String originalKey,
      String originalReference,
      String originalHash,
      String targetPoolId,
      LocalDate disbursementDate) {}

  public record Position(
      int line,
      BigDecimal dispatched,
      BigDecimal accepted,
      BigDecimal rejected,
      BigDecimal returned,
      BigDecimal returnedToSupplier,
      BigDecimal pendingReceipt,
      BigDecimal netAccepted,
      BigDecimal financedAccepted,
      BigDecimal commercialAccepted) {}

  final CommercialSupport s;
  final CreditService credit;
  final RefundBankSimulator bank;

  public FulfillmentService(CommercialSupport s, CreditService credit, RefundBankSimulator bank) {
    this.s = s;
    this.credit = credit;
    this.bank = bank;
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

  String digest(String purpose, Map<String, Object> row, String... fields) {
    var parts = new ArrayList<String>();
    parts.add(purpose);
    for (var f : fields) parts.add(Objects.toString(row.get(f), ""));
    return CryptoSupport.hash(
        Base64.getEncoder().encodeToString(CryptoSupport.canonical(parts.toArray(String[]::new))));
  }

  void anchored(Identity i, String action, String id, String hash) {
    require(
        s.db.queryForObject(
                "select count(*) from cs_audit_event where entity_id=? and action_name=? and"
                    + " resource_id=?",
                Integer.class,
                i.entityId(),
                action,
                anchor(id, hash))
            == 1,
        "Evidencia autenticada ausente: " + action);
  }

  Snapshot snapshot(Map<String, Object> g) {
    require(
        CryptoSupport.hash((String) g.get("snapshot_json")).equals(g.get("snapshot_hash")),
        "Expediente de entrega alterado");
    var x = s.json.readValue((String) g.get("snapshot_json"), Snapshot.class);
    require(
        POLICY.equals(x.policy()) && x.creditId().equals(g.get("credit_id")),
        "Política o crédito del expediente inválidos");
    return x;
  }

  Map<String, Object> scoped(Identity i, String id) {
    var g = s.one("select * from cs_goods_case where id=? and entity_id=?", id, i.entityId());
    var x = snapshot(g);
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "AUDITOR", "COMERCIO");
    if (i.role().equals("COMERCIO")
        && !i.accountId().equals(x.owner())
        && !s.operator(i, x.supplierId())) throw SecurityFault.missing();
    return g;
  }

  Map<String, Object> lock(Identity i, String id) {
    var g = scoped(i, id);
    credit.fulfillmentBasis((String) g.get("credit_id"));
    return s.one("select * from cs_goods_case where id=? for update", id);
  }

  void owner(Identity i, Snapshot x) {
    s.access.role(i, "COMERCIO");
    if (!i.accountId().equals(x.owner())) throw SecurityFault.denied();
  }

  void supplier(Identity i, Snapshot x) {
    s.access.role(i, "COMERCIO");
    if (!s.operator(i, x.supplierId())) throw SecurityFault.denied();
  }

  List<Map<String, Object>> events(String id) {
    return s.db.queryForList(
        "select * from cs_goods_event where case_id=? order by sequence_no", id);
  }

  String eventHash(Map<String, Object> e) {
    return digest(
        "CS-GOODS-EVENT-1",
        e,
        "id",
        "entity_id",
        "case_id",
        "sequence_no",
        "kind",
        "line_no",
        "quantity",
        "evidence_ref",
        "payload_json",
        "request_key",
        "request_hash",
        "actor_id",
        "created_at",
        "previous_hash");
  }

  boolean prior(Map<String, Object> g, String key, Object request) {
    var old =
        s.db.queryForList(
            "select request_hash from cs_goods_event where case_id=? and request_key=?",
            g.get("id"),
            key);
    if (old.isEmpty()) return false;
    require(
        old.getFirst().get("request_hash").equals(s.hash(request)),
        "Clave reutilizada con contenido distinto");
    return true;
  }

  void event(
      Identity i,
      Map<String, Object> g,
      String kind,
      int line,
      BigDecimal quantity,
      String evidence,
      String key,
      Object request,
      Object payload) {
    String id = id();
    long seq = number(g, "version") + 1;
    s.db.update(
        "insert into cs_goods_event values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
        id,
        i.entityId(),
        g.get("id"),
        seq,
        kind,
        line,
        quantity.setScale(3),
        evidence,
        s.encode(payload),
        key,
        s.hash(request),
        i.accountId(),
        now(),
        g.get("last_hash"),
        "0".repeat(64));
    String hash = eventHash(s.one("select * from cs_goods_event where id=?", id));
    s.db.update("update cs_goods_event set event_hash=? where id=?", hash, id);
    s.db.update(
        "update cs_goods_case set version=?,last_hash=?,status=? where id=?",
        seq,
        hash,
        kind.equals("CERRAR_CASO") ? "FINANCIAMIENTO_CONCILIADO" : "ABIERTA",
        g.get("id"));
    s.audit.append(i.entityId(), i.accountId(), "GOODS_EVENT", anchor((String) g.get("id"), hash));
  }

  static final Map<String, String> FIELDS =
      Map.of(
          "cs_goods_dispute",
          "id case_id entity_id line_no amount reason responsible_party created_by created_at",
          "cs_goods_note",
          "id case_id entity_id dispute_id amount reference actor_id created_at",
          "cs_goods_refund",
          "id case_id entity_id note_id dispute_id amount payload_hash authorized_by"
              + " created_at",
          "cs_credit_adjustment",
          "id entity_id case_id credit_id proposal_id dispute_id source_kind source_id delta"
              + " value_date reversal_of created_by created_at");

  String recordHash(String table, Map<String, Object> row) {
    return digest(table + "-1", row, FIELDS.get(table).split(" "));
  }

  void seal(Identity i, String table, String id) {
    var row = s.one("select * from " + table + " where id=?", id);
    String hash = recordHash(table, row);
    s.db.update(
        "update "
            + table
            + " set "
            + (table.equals("cs_credit_adjustment") ? "entry_hash" : "record_hash")
            + "=? where id=?",
        hash,
        id);
    s.audit.append(i.entityId(), i.accountId(), "GOODS_RECORD", anchor(id, hash));
  }

  void verify(Identity i, Map<String, Object> g) {
    snapshot(g);
    String id = (String) g.get("id"), hash = (String) g.get("snapshot_hash");
    anchored(i, "GOODS_CASE", id, hash);
    long seq = 0;
    String lastKind = "";
    for (var e : events(id)) {
      require(
          ++seq == number(e, "sequence_no")
              && hash.equals(e.get("previous_hash"))
              && eventHash(e).equals(e.get("event_hash")),
          "Secuencia de entrega alterada");
      hash = (String) e.get("event_hash");
      lastKind = (String) e.get("kind");
      anchored(i, "GOODS_EVENT", id, hash);
    }
    require(
        seq == number(g, "version")
            && hash.equals(g.get("last_hash"))
            && s.db.queryForObject(
                    "select count(*) from cs_audit_event where entity_id=? and"
                        + " action_name='GOODS_EVENT' and resource_id like ?",
                    Long.class,
                    i.entityId(),
                    id + "_%")
                == seq,
        "Historial truncado frente a auditoría");
    require(
        g.get("status")
            .equals(lastKind.equals("CERRAR_CASO") ? "FINANCIAMIENTO_CONCILIADO" : "ABIERTA"),
        "Estado de expediente inconsistente");
    for (var table : FIELDS.keySet())
      for (var row : s.db.queryForList("select * from " + table + " where case_id=?", id)) {
        String h = recordHash(table, row);
        require(
            h.equals(row.get(table.equals("cs_credit_adjustment") ? "entry_hash" : "record_hash")),
            "Registro de entrega alterado");
        anchored(i, "GOODS_RECORD", (String) row.get("id"), h);
        if (table.equals("cs_goods_refund"))
          require(
              CryptoSupport.hash((String) row.get("payload_json")).equals(row.get("payload_hash")),
              "Instrucción de reintegro alterada");
      }
    for (var pair :
        Map.of(
                "ABRIR_DISPUTA",
                "cs_goods_dispute",
                "NOTA_CREDITO",
                "cs_goods_note",
                "AUTORIZAR_REINTEGRO",
                "cs_goods_refund",
                "APLICAR_AJUSTE",
                "cs_credit_adjustment",
                "PROPONER_AJUSTE",
                "cs_goods_proposal")
            .entrySet()) {
      int expected =
          s.db.queryForObject(
              "select count(*) from cs_goods_event where case_id=? and kind=?",
              Integer.class,
              id,
              pair.getKey());
      require(
          s.db.queryForObject(
                  "select count(*) from " + pair.getValue() + " where case_id=?", Integer.class, id)
              == expected,
          "Registro económico eliminado");
    }
    for (var q : s.db.queryForList("select * from cs_goods_proposal where case_id=?", id)) {
      require(
          CryptoSupport.hash((String) q.get("content_json")).equals(q.get("content_hash")),
          "Adenda alterada");
      anchored(i, "GOODS_PROPOSAL", (String) q.get("id"), (String) q.get("content_hash"));
      var content = s.json.readTree((String) q.get("content_json"));
      require(
          content.path("amount").decimalValue().compareTo(decimal(q, "amount")) == 0
              && content.path("kind").asString().equals(q.get("kind"))
              && content.path("disputeId").asString().equals(q.get("dispute_id"))
              && Objects.equals(
                  content.path("sourceId").isNull() ? null : content.path("sourceId").asString(),
                  q.get("source_id")),
          "Adenda y condiciones no coinciden");
      if (q.get("accepted_by") != null)
        anchored(
            i,
            "GOODS_ACCEPTED",
            (String) q.get("id"),
            digest("CS-GOODS-ACCEPT-1", q, "id", "content_hash", "accepted_by", "accepted_at"));
    }
    verifyProjections(i, g);
    require(
        s.audit.verify(i.entityId(), s.audit.checkpoint(i.entityId())),
        "Auditoría de entregas inválida");
  }

  // Mutable workflow states must agree with authenticated, append-only evidence.
  void verifyProjections(Identity i, Map<String, Object> g) {
    String id = (String) g.get("id");
    var refundStates = new HashMap<String, String>();
    var attempts = new HashMap<String, Long>();
    var references = new HashMap<String, String>();
    var proposalStates = new HashMap<String, String>();
    var acceptedActors = new HashMap<String, String>();
    var disputeStates = new HashMap<String, String>();
    var receipts = new HashMap<String, Map<String, Object>>();
    for (var row : s.db.queryForList("select * from cs_goods_inbox where case_id=?", id)) {
      var r = s.json.readValue((String) row.get("receipt_json"), RefundBankSimulator.Receipt.class);
      String h = s.hash(List.of(r.eventId(), r.order(), r.externalRef(), r.status(), r.version()));
      require(
          bank.authentic(r)
              && h.equals(row.get("receipt_hash"))
              && r.eventId().equals(row.get("event_id"))
              && r.order().refundKey().equals(row.get("refund_id"))
              && r.order().entityId().equals(i.entityId())
              && i.entityId().equals(row.get("entity_id")),
          "Comprobante de reintegro alterado");
      require(receipts.put(h, row) == null, "Comprobante duplicado");
    }
    for (var e : events(id)) {
      var p = s.json.readTree((String) e.get("payload_json"));
      String refund = p.path("refundId").asString(),
          proposal = p.path("proposalId").asString(),
          dispute = p.path("disputeId").asString();
      switch ((String) e.get("kind")) {
        case "AUTORIZAR_REINTEGRO" -> {
          refundStates.put(refund, "LISTO");
          attempts.put(refund, 0L);
        }
        case "INTENTO_REINTEGRO" -> {
          refundStates.put(refund, "EN_PROCESO");
          attempts.merge(refund, 1L, Long::sum);
        }
        case "REINTEGRO_INCIERTO" -> refundStates.put(refund, "INCIERTO");
        case "CANCELAR_REINTEGRO" -> refundStates.put(refund, "CANCELADO");
        case "RECIBIR_REINTEGRO" -> {
          var inbox = receipts.remove(p.path("receiptHash").asString());
          require(
              inbox != null && refund.equals(inbox.get("refund_id")),
              "Falta comprobante del evento bancario");
          var receipt =
              s.json.readValue(
                  (String) inbox.get("receipt_json"), RefundBankSimulator.Receipt.class);
          var authorization =
              s.one(
                  "select payload_hash from cs_goods_refund where id=? and case_id=?", refund, id);
          String next =
              !s.hash(receipt.order()).equals(authorization.get("payload_hash"))
                  ? "DISCREPANCIA"
                  : receipt.status().equals("PENDIENTE") ? "INCIERTO" : receipt.status();
          require(
              next.equals(p.path("status").asString()),
              "Resultado bancario no coincide con evidencia");
          String previous = refundStates.get(refund);
          require(previous != null, "Respuesta sin autorización");
          if (!Set.of("CONFIRMADO", "RECHAZADO").contains(previous)) {
            refundStates.put(refund, next);
            references.put(refund, receipt.externalRef());
          }
        }
        case "ABRIR_DISPUTA" -> disputeStates.put(dispute, "ABIERTA");
        case "CERRAR_DISPUTA" -> disputeStates.put(dispute, "RESUELTA");
        case "PROPONER_AJUSTE" -> proposalStates.put(proposal, "PROPUESTA");
        case "ACEPTAR_AJUSTE" -> {
          proposalStates.put(proposal, "ACEPTADA");
          acceptedActors.put(proposal, (String) e.get("actor_id"));
        }
        case "CANCELAR_PROPUESTA" -> proposalStates.put(proposal, "CANCELADA");
        case "APLICAR_AJUSTE" -> {
          var a =
              s.one(
                  "select * from cs_credit_adjustment where id=? and case_id=?",
                  p.path("adjustmentId").asString(),
                  id);
          proposalStates.put((String) a.get("proposal_id"), "APLICADA");
          if (a.get("reversal_of") != null)
            disputeStates.put((String) a.get("dispute_id"), "ABIERTA");
        }
        default -> {}
      }
    }
    require(receipts.isEmpty(), "Comprobante sin evento autenticado");
    for (var r : s.db.queryForList("select * from cs_goods_refund where case_id=?", id)) {
      String key = (String) r.get("id");
      require(
          Objects.equals(refundStates.get(key), r.get("status"))
              && Objects.equals(attempts.get(key), number(r, "attempts"))
              && Objects.equals(references.get(key), r.get("external_ref")),
          "Estado de reintegro sin respaldo en historial");
    }
    for (var p : s.db.queryForList("select * from cs_goods_proposal where case_id=?", id)) {
      String key = (String) p.get("id");
      require(
          Objects.equals(proposalStates.get(key), p.get("status"))
              && Objects.equals(acceptedActors.get(key), p.get("accepted_by")),
          "Estado de adenda sin respaldo en historial");
    }
    for (var d : s.db.queryForList("select * from cs_goods_dispute where case_id=?", id))
      require(
          Objects.equals(disputeStates.get(d.get("id")), d.get("status")),
          "Estado de disputa sin respaldo en historial");
  }

  @SuppressWarnings("unchecked")
  public Map<String, Object> open(FulfillmentRequests.Open request) {
    var i = admin();
    var basis = credit.fulfillmentBasis(request.creditId());
    var old =
        s.db.queryForList("select id from cs_goods_case where credit_id=?", request.creditId());
    if (!old.isEmpty()) return view(i, (String) old.getFirst().get("id"));
    var c = (Map<String, Object>) basis.get("credit");
    var o = (Map<String, Object>) basis.get("order");
    var pay = (Map<String, Object>) basis.get("payment");
    var auth = (Map<String, Object>) basis.get("authorization");
    var rev = (JsonNode) basis.get("historicalRevision");
    var data = s.json.readTree(rev.path("snapshot_json").asString()).path("lines");
    BigDecimal principal = decimal(c, "principal");
    var weights = new ArrayList<FulfillmentMath.Weight>();
    int n = 0;
    for (var l : data)
      weights.add(
          new FulfillmentMath.Weight(++n, l.path("calculation").path("eligible").decimalValue()));
    var allocation = FulfillmentMath.allocate(principal, weights);
    var lines = new ArrayList<Line>();
    n = 0;
    for (var l : data) {
      n++;
      lines.add(
          new Line(
              n,
              l.path("productId").asString(),
              l.path("name").asString(),
              l.path("baseUnit").asString(),
              l.path("calculation").path("baseQuantity").decimalValue(),
              l.path("calculation").path("total").decimalValue(),
              l.path("calculation").path("eligible").decimalValue(),
              allocation.get(n)));
    }
    var reservation =
        s.one(
            "select r.* from cs_risk_reservation r join cs_credit_offer f on f.reservation_id=r.id"
                + " where f.id=?",
            c.get("offer_id"));
    var line = s.one("select pool_id from cs_risk_line where id=?", reservation.get("line_id"));
    Snapshot x =
        new Snapshot(
            POLICY,
            request.creditId(),
            (String) o.get("id"),
            rev.path("revision").asLong(),
            (String) o.get("commerce_id"),
            (String) o.get("supplier_id"),
            (String) basis.get("owner"),
            principal,
            rev.path("total").decimalValue(),
            rev.path("shipping").decimalValue(),
            lines,
            (String) pay.get("instruction_key"),
            (String) pay.get("external_ref"),
            (String) auth.get("payload_hash"),
            (String) line.get("pool_id"),
            ((java.sql.Date) c.get("effective_date")).toLocalDate());
    require(
        x.lines().stream().allMatch(l -> l.ordered().signum() > 0),
        "Cantidades históricas inválidas");
    String id = id(), json = s.encode(x), hash = CryptoSupport.hash(json);
    s.db.update(
        "insert into cs_goods_case values(?,?,?,?,?,?,?,?,'ABIERTA',0,?)",
        id,
        i.entityId(),
        request.creditId(),
        x.commerceId(),
        x.supplierId(),
        x.orderId(),
        json,
        hash,
        hash);
    s.audit.append(i.entityId(), i.accountId(), "GOODS_CASE", anchor(id, hash));
    return view(i, id);
  }

  public List<Map<String, Object>> candidates() {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN");
    return s.lower(
        s.db.queryForList(
            "select c.id,c.credit_number from cs_originated_credit c where c.entity_id=? and"
                + " c.status='ACTIVO_SIMULACION' and not exists(select 1 from cs_goods_case g where"
                + " g.credit_id=c.id) order by c.created_at",
            i.entityId()));
  }

  public List<Map<String, Object>> list() {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "AUDITOR", "COMERCIO");
    String filter =
        i.role().equals("COMERCIO")
            ? " and (c.owner_account=? or exists(select 1 from cs_supplier_operator z where"
                + " z.supplier_id=g.supplier_id and z.account_id=? and z.active=true))"
            : "";
    return s.lower(
        s.db.queryForList(
            "select g.id,g.credit_id,g.status,g.version from cs_goods_case g join cs_commerce c on"
                + " c.id=g.commerce_id where g.entity_id=?"
                + filter
                + " order by g.id",
            i.role().equals("COMERCIO")
                ? new Object[] {i.entityId(), i.accountId(), i.accountId()}
                : new Object[] {i.entityId()}));
  }

  BigDecimal sum(String sql, Object... args) {
    return s.db.queryForObject(sql, BigDecimal.class, args);
  }

  List<Position> positions(Snapshot x, String id) {
    var result = new ArrayList<Position>();
    var all = events(id);
    for (var line : x.lines()) {
      var counts = new HashMap<String, BigDecimal>();
      for (var e : all)
        if (number(e, "line_no") == line.line())
          counts.merge((String) e.get("kind"), decimal(e, "quantity"), BigDecimal::add);
      BigDecimal sent = counts.getOrDefault("DESPACHO", BigDecimal.ZERO),
          accepted = counts.getOrDefault("ACEPTACION", BigDecimal.ZERO),
          rejected = counts.getOrDefault("RECHAZO", BigDecimal.ZERO),
          returned = counts.getOrDefault("DEVOLUCION", BigDecimal.ZERO),
          back = counts.getOrDefault("RETORNO_PROVEEDOR", BigDecimal.ZERO);
      var net = accepted.subtract(returned);
      result.add(
          new Position(
              line.line(),
              sent,
              accepted,
              rejected,
              returned,
              back,
              sent.subtract(accepted).subtract(rejected),
              net,
              FulfillmentMath.recognized(line.financed(), net, line.ordered()),
              FulfillmentMath.recognized(line.gross(), net, line.ordered())));
    }
    return result;
  }

  BigDecimal accepted(List<Position> positions) {
    return positions.stream()
        .map(Position::financedAccepted)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  BigDecimal adjustment(String id, String kind) {
    return sum(
        "select coalesce(sum(delta),0) from cs_credit_adjustment where case_id=?"
            + (kind == null ? "" : " and source_kind=?"),
        kind == null ? new Object[] {id} : new Object[] {id, kind});
  }

  BigDecimal refunds(String id, boolean confirmed) {
    return sum(
        "select coalesce(sum(amount),0) from cs_goods_refund where case_id=? and status "
            + (confirmed ? "='CONFIRMADO'" : "not in ('RECHAZADO','CANCELADO')"),
        id);
  }

  BigDecimal pendingComp(String id) {
    return sum(
        "select coalesce(sum(amount),0) from cs_goods_proposal where case_id=? and"
            + " kind='COMPENSACION' and status in ('PROPUESTA','ACEPTADA')",
        id);
  }

  BigDecimal reserved(String id) {
    return refunds(id, false).subtract(adjustment(id, "COMPENSACION")).add(pendingComp(id));
  }

  BigDecimal unresolved(Snapshot x, String id, List<Position> p) {
    return x.principal()
        .subtract(accepted(p))
        .subtract(refunds(id, true))
        .add(adjustment(id, "COMPENSACION"))
        .max(BigDecimal.ZERO);
  }

  Map<String, Object> view(Identity i, String id) {
    var g = lock(i, id);
    verify(i, g);
    var x = snapshot(g);
    var p = positions(x, id);
    var result = s.lower(g);
    result.remove("snapshot_json");
    result.put("snapshot", x);
    result.put("positions", p);
    BigDecimal accepted = accepted(p),
        received = refunds(id, true),
        comp = adjustment(id, "COMPENSACION").negate(),
        applied = adjustment(id, "REINTEGRO").negate();
    result.put(
        "financing",
        Map.of(
            "disbursed",
            x.principal(),
            "accepted",
            accepted,
            "unaccepted",
            x.principal().subtract(accepted),
            "refundCommitted",
            refunds(id, false),
            "refundConfirmed",
            received,
            "refundApplied",
            applied,
            "unappliedRefund",
            received.subtract(applied),
            "compensation",
            comp,
            "unresolved",
            unresolved(x, id, p),
            "netCapital",
            x.principal().add(adjustment(id, null))));
    BigDecimal commercialAccepted =
        p.stream().map(Position::commercialAccepted).reduce(BigDecimal.ZERO, BigDecimal::add);
    result.put(
        "commercial",
        Map.of(
            "orderTotal",
            x.orderTotal(),
            "acceptedGoods",
            commercialAccepted,
            "shippingOutsideCredit",
            x.shipping(),
            "unacceptedOwnFunding",
            x.orderTotal()
                .subtract(x.shipping())
                .subtract(commercialAccepted)
                .subtract(x.principal().subtract(accepted))
                .max(BigDecimal.ZERO),
            "notice",
            "Aporte propio y flete se muestran separados; no se devuelven desde el capital"
                + " financiado."));
    for (var table :
        Map.of(
                "disputes",
                "cs_goods_dispute",
                "notes",
                "cs_goods_note",
                "refunds",
                "cs_goods_refund",
                "proposals",
                "cs_goods_proposal",
                "adjustments",
                "cs_credit_adjustment")
            .entrySet()) {
      var rows =
          s.lower(
              s.db.queryForList(
                  "select * from " + table.getValue() + " where case_id=? order by id", id));
      for (var row : rows) {
        row.remove("payload_json");
        if (table.getKey().equals("proposals"))
          row.put("content", s.json.readTree((String) row.get("content_json")));
      }
      result.put(table.getKey(), rows);
    }
    result.put("history", s.lower(events(id)));
    result.put("owner", i.accountId().equals(x.owner()));
    result.put("supplierOperator", s.operator(i, x.supplierId()));
    result.put(
        "notice",
        "Simulación. Nota de crédito, retorno bancario y ajuste del crédito son hechos distintos."
            + " El cronograma y la restitución de línea se integran en B09.");
    return result;
  }

  public Map<String, Object> get(String id) {
    return view(s.access.current(), id);
  }

  public Map<String, Object> movement(String id, FulfillmentRequests.Movement q) {
    var i = s.access.current();
    var g = lock(i, id);
    verify(i, g);
    var x = snapshot(g);
    if (q.kind() == FulfillmentRequests.MovementKind.DESPACHO
        || q.kind() == FulfillmentRequests.MovementKind.RETORNO_PROVEEDOR) supplier(i, x);
    else owner(i, x);
    if (prior(g, q.requestKey(), q)) return view(i, id);
    version(g, q.expectedVersion());
    var line =
        x.lines().stream()
            .filter(l -> l.line() == q.line())
            .findFirst()
            .orElseThrow(SecurityFault::missing);
    if (line.baseUnit().equals("NIU"))
      require(q.quantity().stripTrailingZeros().scale() <= 0, "Unidades físicas enteras");
    var p = positions(x, id);
    var a = p.stream().filter(z -> z.line() == q.line()).findFirst().orElseThrow();
    BigDecimal qty = q.quantity();
    switch (q.kind()) {
      case DESPACHO -> {
        require(
            qty.compareTo(line.ordered().subtract(a.netAccepted()).subtract(a.pendingReceipt()))
                <= 0,
            "Despacho superior a lo pendiente, incluidos reemplazos");
        BigDecimal projected = BigDecimal.ZERO;
        for (var z : p) {
          var l = x.lines().stream().filter(t -> t.line() == z.line()).findFirst().orElseThrow();
          projected =
              projected.add(
                  FulfillmentMath.recognized(
                      l.financed(),
                      z.netAccepted()
                          .add(z.pendingReceipt())
                          .add(z.line() == q.line() ? qty : BigDecimal.ZERO),
                      l.ordered()));
        }
        require(
            projected.add(reserved(id)).compareTo(x.principal()) <= 0,
            "El despacho se superpone con fondos comprometidos para reintegro o compensación");
        var product =
            s.one("select * from cs_catalog_item where id=? for update", line.productId());
        BigDecimal other =
            sum(
                "select coalesce(sum(quantity_base),0) from cs_stock_hold where product_id=? and"
                    + " not(order_id=? and revision=?) and (status='FINANCIADA' or (status='ACTIVA'"
                    + " and expires_at>?))",
                line.productId(),
                x.orderId(),
                x.revision(),
                now());
        require(
            decimal(product, "stock_base").subtract(other).compareTo(qty) >= 0,
            "Stock físico insuficiente sin invadir otras reservas");
        s.db.update(
            "update cs_catalog_item set stock_base=stock_base-?,version=version+1 where id=?",
            qty,
            line.productId());
        var holds =
            s.db.queryForList(
                "select * from cs_stock_hold where order_id=? and revision=? and product_id=? for"
                    + " update",
                x.orderId(),
                x.revision(),
                line.productId());
        if (!holds.isEmpty()) {
          var h = holds.getFirst();
          BigDecimal left =
              Set.of("FINANCIADA", "ACTIVA").contains(h.get("status"))
                  ? decimal(h, "quantity_base").subtract(qty).max(BigDecimal.ZERO)
                  : BigDecimal.ZERO;
          s.db.update(
              "update cs_stock_hold set quantity_base=?,status=? where order_id=? and revision=?"
                  + " and product_id=?",
              left,
              left.signum() == 0 ? "CONSUMIDA" : "FINANCIADA",
              x.orderId(),
              x.revision(),
              line.productId());
        }
      }
      case ACEPTACION -> {
        require(
            qty.compareTo(a.pendingReceipt()) <= 0, "No se acepta más de lo despachado pendiente");
        BigDecimal next =
            accepted(p)
                .subtract(a.financedAccepted())
                .add(
                    FulfillmentMath.recognized(
                        line.financed(), a.netAccepted().add(qty), line.ordered()));
        require(
            next.add(reserved(id)).compareTo(x.principal()) <= 0,
            "Aceptación incompatible con reintegro o compensación reservados");
      }
      case RECHAZO ->
          require(
              qty.compareTo(a.pendingReceipt()) <= 0,
              "Rechazo superior a lo pendiente de recepción");
      case DEVOLUCION ->
          require(qty.compareTo(a.netAccepted()) <= 0, "No se devuelve más de lo aceptado");
      case RETORNO_PROVEEDOR ->
          require(
              qty.compareTo(a.returned().subtract(a.returnedToSupplier())) <= 0,
              "Retorno superior a devolución declarada");
    }
    event(
        i,
        g,
        q.kind().name(),
        q.line(),
        qty,
        q.evidenceRef(),
        q.requestKey(),
        q,
        Map.of("stockRestocked", false));
    return view(i, id);
  }

  public Map<String, Object> dispute(String id, FulfillmentRequests.Dispute q) {
    var i = s.access.current();
    var g = lock(i, id);
    verify(i, g);
    var x = snapshot(g);
    if (!i.role().equals("ENTIDAD_ADMIN")) owner(i, x);
    else s.access.strong(i);
    if (prior(g, q.requestKey(), q)) return view(i, id);
    version(g, q.expectedVersion());
    require(
        q.line() == 0 || x.lines().stream().anyMatch(l -> l.line() == q.line()),
        "Línea desconocida");
    if (q.line() != 0) {
      var target = x.lines().stream().filter(l -> l.line() == q.line()).findFirst().orElseThrow();
      var position =
          positions(x, id).stream().filter(l -> l.line() == q.line()).findFirst().orElseThrow();
      require(
          q.amount()
                  .add(
                      sum(
                          "select coalesce(sum(amount),0) from cs_goods_dispute where case_id=? and"
                              + " line_no=? and status='ABIERTA'",
                          id,
                          q.line()))
                  .compareTo(target.financed().subtract(position.financedAccepted()))
              <= 0,
          "Disputa superior a la diferencia de su línea");
    }
    BigDecimal claims =
        sum(
            "select coalesce(sum(amount),0) from cs_goods_dispute where case_id=? and"
                + " status='ABIERTA'",
            id);
    require(
        claims.add(q.amount()).compareTo(x.principal().subtract(accepted(positions(x, id)))) <= 0,
        "Disputas superpuestas o mayores a la diferencia financiada");
    String dispute = id();
    s.db.update(
        "insert into cs_goods_dispute values(?,?,?,?,?,?,'PROVEEDOR',?,?,'ABIERTA',?)",
        dispute,
        id,
        i.entityId(),
        q.line(),
        q.amount(),
        q.reason(),
        i.accountId(),
        now(),
        "0".repeat(64));
    seal(i, "cs_goods_dispute", dispute);
    event(
        i,
        g,
        "ABRIR_DISPUTA",
        0,
        BigDecimal.ZERO,
        q.reason(),
        q.requestKey(),
        q,
        Map.of("disputeId", dispute));
    return view(i, id);
  }

  public Map<String, Object> note(String id, FulfillmentRequests.Note q) {
    var i = s.access.current();
    var g = lock(i, id);
    verify(i, g);
    supplier(i, snapshot(g));
    if (prior(g, q.requestKey(), q)) return view(i, id);
    version(g, q.expectedVersion());
    var dispute =
        s.one(
            "select * from cs_goods_dispute where id=? and case_id=? and status='ABIERTA'",
            q.disputeId(),
            id);
    require(
        sum("select coalesce(sum(amount),0) from cs_goods_note where dispute_id=?", q.disputeId())
                .add(q.amount())
                .compareTo(decimal(dispute, "amount"))
            <= 0,
        "Notas exceden la disputa");
    String note = id();
    s.db.update(
        "insert into cs_goods_note values(?,?,?,?,?,?,?,?,?)",
        note,
        id,
        i.entityId(),
        q.disputeId(),
        q.amount(),
        q.reference(),
        i.accountId(),
        now(),
        "0".repeat(64));
    seal(i, "cs_goods_note", note);
    event(
        i,
        g,
        "NOTA_CREDITO",
        0,
        BigDecimal.ZERO,
        q.reference(),
        q.requestKey(),
        q,
        Map.of("noteId", note));
    return view(i, id);
  }

  void noPendingReceipts(Snapshot x, String id) {
    require(
        positions(x, id).stream().allMatch(p -> p.pendingReceipt().signum() == 0),
        "Registre aceptación o rechazo de los despachos pendientes antes de resolver dinero");
  }

  void authority(Identity i, BigDecimal amount) {
    var m =
        s.one(
            "select * from cs_risk_mandate where entity_id=? and account_id=?",
            i.entityId(),
            i.accountId());
    require(
        decimal(m, "ceiling").compareTo(amount) >= 0
            && !((java.sql.Date) m.get("valid_until")).toLocalDate().isBefore(today()),
        "Facultad vigente insuficiente");
  }

  public Map<String, Object> authorizeRefund(String id, FulfillmentRequests.Refund q) {
    var i = admin();
    var g = lock(i, id);
    verify(i, g);
    if (prior(g, q.requestKey(), q)) return view(i, id);
    version(g, q.expectedVersion());
    authority(i, q.amount());
    var x = snapshot(g);
    noPendingReceipts(x, id);
    var note = s.one("select * from cs_goods_note where id=? and case_id=?", q.noteId(), id);
    s.one(
        "select id from cs_goods_dispute where id=? and status='ABIERTA'", note.get("dispute_id"));
    require(
        sum(
                    "select coalesce(sum(amount),0) from cs_goods_refund where note_id=? and status"
                        + " not in ('RECHAZADO','CANCELADO')",
                    q.noteId())
                .add(q.amount())
                .compareTo(decimal(note, "amount"))
            <= 0,
        "Reintegro excede nota no utilizada");
    require(
        accepted(positions(x, id)).add(reserved(id)).add(q.amount()).compareTo(x.principal()) <= 0,
        "Reintegro excede diferencia no comprometida");
    String refund = id();
    var packet =
        new RefundBankSimulator.Order(
            i.entityId(),
            refund,
            x.originalKey(),
            x.originalReference(),
            x.originalHash(),
            x.creditId(),
            x.targetPoolId(),
            q.amount(),
            "PEN",
            today());
    s.db.update(
        "insert into cs_goods_refund values(?,?,?,?,?,?,?,?,?,?,'LISTO',0,0,null,?)",
        refund,
        id,
        i.entityId(),
        q.noteId(),
        note.get("dispute_id"),
        q.amount(),
        s.encode(packet),
        s.hash(packet),
        i.accountId(),
        now(),
        "0".repeat(64));
    seal(i, "cs_goods_refund", refund);
    event(
        i,
        g,
        "AUTORIZAR_REINTEGRO",
        0,
        BigDecimal.ZERO,
        "SIM-REINTEGRO",
        q.requestKey(),
        q,
        Map.of("refundId", refund));
    return view(i, id);
  }

  Map<String, Object> refund(Identity i, String id) {
    return s.one("select * from cs_goods_refund where id=? and entity_id=?", id, i.entityId());
  }

  public String refundCase(String id) {
    var i = admin();
    return (String) refund(i, id).get("case_id");
  }

  public RefundBankSimulator.Order prepareRefund(String id, boolean retry, boolean absent) {
    var i = admin();
    var r = refund(i, id);
    var g = lock(i, (String) r.get("case_id"));
    verify(i, g);
    r = refund(i, id);
    if (!retry && !r.get("status").equals("LISTO")) return null;
    if (retry)
      require(
          r.get("status").equals("INCIERTO")
              && absent
              && number(r, "lease_until") <= now()
              && number(r, "attempts") < 3,
          "Reintento requiere consulta sin registro, espera y menos de tres intentos");
    authority(i, decimal(r, "amount"));
    var packet = s.json.readValue((String) r.get("payload_json"), RefundBankSimulator.Order.class);
    s.db.update(
        "update cs_goods_refund set status='EN_PROCESO',attempts=attempts+1,lease_until=? where"
            + " id=?",
        now() + 30000,
        id);
    event(
        i,
        g,
        "INTENTO_REINTEGRO",
        0,
        BigDecimal.ZERO,
        "SIM-ENVIO",
        "attempt-" + id + "-" + number(r, "attempts"),
        List.of(id, number(r, "attempts")),
        Map.of("refundId", id));
    return packet;
  }

  public Map<String, Object> receiveRefund(String id, RefundBankSimulator.Receipt receipt) {
    var i = admin();
    var r = refund(i, id);
    String caseId = (String) r.get("case_id");
    var g = lock(i, caseId);
    verify(i, g);
    r = refund(i, id);
    if (receipt == null) {
      if (!Set.of("CONFIRMADO", "RECHAZADO", "CANCELADO", "DISCREPANCIA")
          .contains(r.get("status"))) {
        require(!r.get("status").equals("LISTO"), "Reintegro aún no enviado");
        if (!r.get("status").equals("INCIERTO")) {
          s.db.update("update cs_goods_refund set status='INCIERTO' where id=?", id);
          event(
              i,
              g,
              "REINTEGRO_INCIERTO",
              0,
              BigDecimal.ZERO,
              "SIM-SIN-RESPUESTA",
              "unknown-" + id + "-" + number(r, "attempts"),
              List.of(id, number(r, "attempts")),
              Map.of("refundId", id));
        }
      }
      return view(i, caseId);
    }
    require(bank.authentic(receipt), "Respuesta de reintegro no autenticada");
    require(
        receipt.order().refundKey().equals(id) && receipt.order().entityId().equals(i.entityId()),
        "Respuesta de otro reintegro");
    String h =
        s.hash(
            List.of(
                receipt.eventId(),
                receipt.order(),
                receipt.externalRef(),
                receipt.status(),
                receipt.version()));
    var old =
        s.db.queryForList(
            "select * from cs_goods_inbox where event_id=? and entity_id=?",
            receipt.eventId(),
            i.entityId());
    if (!old.isEmpty()) {
      require(
          old.getFirst().get("receipt_hash").equals(h)
              && old.getFirst().get("refund_id").equals(id),
          "Evento repetido con otro contenido");
      return view(i, caseId);
    }
    require(
        !Set.of("LISTO", "CANCELADO").contains(r.get("status")),
        "No se aplica respuesta a reintegro no enviado");
    String next =
        !s.hash(receipt.order()).equals(r.get("payload_hash"))
            ? "DISCREPANCIA"
            : receipt.status().equals("PENDIENTE") ? "INCIERTO" : receipt.status();
    require(
        Set.of("DISCREPANCIA", "INCIERTO", "CONFIRMADO", "RECHAZADO").contains(next),
        "Estado bancario inválido");
    if (Set.of("CONFIRMADO", "RECHAZADO").contains(r.get("status")))
      require(
          next.equals(r.get("status")) || receipt.status().equals("PENDIENTE"),
          "Resultado definitivo contradictorio");
    s.db.update(
        "insert into cs_goods_inbox values(?,?,?,?,?,?)",
        receipt.eventId(),
        i.entityId(),
        caseId,
        id,
        s.encode(receipt),
        h);
    if (!Set.of("CONFIRMADO", "RECHAZADO").contains(r.get("status")))
      s.db.update(
          "update cs_goods_refund set status=?,external_ref=? where id=?",
          next,
          receipt.externalRef(),
          id);
    event(
        i,
        g,
        "RECIBIR_REINTEGRO",
        0,
        BigDecimal.ZERO,
        "SIM-BANCO",
        "bank-" + h,
        List.of(receipt.eventId(), h),
        Map.of("refundId", id, "receiptHash", h, "status", next));
    return view(i, caseId);
  }

  public Map<String, Object> cancelRefund(String id, FulfillmentRequests.Command q) {
    var i = admin();
    var r = refund(i, id);
    var g = lock(i, (String) r.get("case_id"));
    verify(i, g);
    if (prior(g, q.requestKey(), List.of(id, q))) return view(i, (String) g.get("id"));
    version(g, q.expectedVersion());
    r = refund(i, id);
    require(
        r.get("status").equals("LISTO") && number(r, "attempts") == 0,
        "No se cancela un reintegro posiblemente enviado");
    s.db.update("update cs_goods_refund set status='CANCELADO' where id=?", id);
    event(
        i,
        g,
        "CANCELAR_REINTEGRO",
        0,
        BigDecimal.ZERO,
        "SIM-CANCELAR",
        q.requestKey(),
        List.of(id, q),
        Map.of("refundId", id));
    return view(i, (String) g.get("id"));
  }

  BigDecimal pendingProposals(String kind, String source, String except) {
    return sum(
        "select coalesce(sum(amount),0) from cs_goods_proposal where kind=? and source_id=? and"
            + " id<>? and status in ('PROPUESTA','ACEPTADA')",
        kind,
        source,
        except);
  }

  void validateProposal(
      Map<String, Object> g,
      String disputeId,
      String kind,
      String source,
      BigDecimal amount,
      String except) {
    String id = (String) g.get("id");
    var x = snapshot(g);
    var dispute = s.one("select * from cs_goods_dispute where id=? and case_id=?", disputeId, id);
    noPendingReceipts(x, id);
    if (!kind.equals("REVERSO")) {
      require(
          dispute.get("status").equals("ABIERTA"),
          "Disputa cerrada; registre una nueva si corresponde");
      BigDecimal already =
          sum(
                  "select coalesce(sum(delta),0) from cs_credit_adjustment where dispute_id=?",
                  disputeId)
              .negate();
      BigDecimal pending =
          sum(
              "select coalesce(sum(amount),0) from cs_goods_proposal where dispute_id=? and"
                  + " kind<>'REVERSO' and id<>? and status in ('PROPUESTA','ACEPTADA')",
              disputeId,
              except);
      require(
          already.add(pending).add(amount).compareTo(decimal(dispute, "amount")) <= 0,
          "Ajuste supera el importe pendiente de la disputa");
    }
    if (kind.equals("REINTEGRO")) {
      var refund =
          s.one(
              "select * from cs_goods_refund where id=? and case_id=? and dispute_id=? and"
                  + " status='CONFIRMADO'",
              source,
              id,
              disputeId);
      BigDecimal used =
          sum(
                  "select coalesce(sum(delta),0) from cs_credit_adjustment where"
                      + " source_kind='REINTEGRO' and source_id=?",
                  source)
              .negate();
      require(
          used.add(pendingProposals(kind, source, except))
                  .add(amount)
                  .compareTo(decimal(refund, "amount"))
              <= 0,
          "No hay reintegro conciliado libre para este ajuste");
    } else if (kind.equals("COMPENSACION")) {
      BigDecimal pending =
          sum(
              "select coalesce(sum(amount),0) from cs_goods_proposal where case_id=? and"
                  + " kind='COMPENSACION' and id<>? and status in ('PROPUESTA','ACEPTADA')",
              id,
              except);
      require(
          accepted(positions(x, id))
                  .add(refunds(id, false))
                  .subtract(adjustment(id, "COMPENSACION"))
                  .add(pending)
                  .add(amount)
                  .compareTo(x.principal())
              <= 0,
          "Compensación se superpone a entrega o reintegro");
    } else {
      var original =
          s.one(
              "select * from cs_credit_adjustment where id=? and case_id=? and dispute_id=?",
              source,
              id,
              disputeId);
      require(
          decimal(original, "delta").signum() < 0 && original.get("reversal_of") == null,
          "Solo se revierte un ajuste original reductor");
      require(
          sum("select coalesce(sum(delta),0) from cs_credit_adjustment where reversal_of=?", source)
                  .add(pendingProposals("REVERSO", source, except))
                  .add(amount)
                  .compareTo(decimal(original, "delta").abs())
              <= 0,
          "Reverso superior al importe reversible");
    }
  }

  public Map<String, Object> propose(String id, FulfillmentRequests.Proposal q) {
    var i = admin();
    var g = lock(i, id);
    verify(i, g);
    if (prior(g, q.requestKey(), q)) return view(i, id);
    version(g, q.expectedVersion());
    authority(i, q.amount());
    validateProposal(g, q.disputeId(), q.kind().name(), q.sourceId(), q.amount(), "");
    String proposal = id();
    var content = new LinkedHashMap<String, Object>();
    content.put("policy", POLICY);
    content.put("caseId", id);
    content.put("creditId", g.get("credit_id"));
    content.put("disputeId", q.disputeId());
    content.put("kind", q.kind());
    content.put(
        "sourceId",
        q.kind() == FulfillmentRequests.AdjustmentKind.COMPENSACION ? null : q.sourceId());
    content.put("amount", q.amount());
    content.put(
        "delta",
        q.kind() == FulfillmentRequests.AdjustmentKind.REVERSO ? q.amount() : q.amount().negate());
    content.put("reason", q.reason());
    content.put(
        "effect",
        q.kind() == FulfillmentRequests.AdjustmentKind.COMPENSACION
            ? "ENTIDAD_ASUME_REDUCCION_SIN_REINTEGRO_BANCARIO"
            : q.kind() == FulfillmentRequests.AdjustmentKind.REVERSO
                ? "RESTAURA_CAPITAL_SIN_DESHACER_EL_MOVIMIENTO_BANCARIO"
                : "APLICA_REINTEGRO_CONCILIADO_A_CAPITAL");
    content.put("scheduleStatus", "REQUIERE_RECONCILIACION_B09; CRONOGRAMA_ORIGINAL_CONSERVADO");
    String json = s.encode(content), hash = CryptoSupport.hash(json);
    s.db.update(
        "insert into cs_goods_proposal values(?,?,?,?,?,?,?,?,?,?,?,?,'PROPUESTA',null,null)",
        proposal,
        i.entityId(),
        id,
        q.disputeId(),
        q.kind().name(),
        content.get("sourceId"),
        q.amount(),
        q.reason(),
        json,
        hash,
        i.accountId(),
        now());
    s.audit.append(i.entityId(), i.accountId(), "GOODS_PROPOSAL", anchor(proposal, hash));
    event(
        i,
        g,
        "PROPONER_AJUSTE",
        0,
        BigDecimal.ZERO,
        q.reason(),
        q.requestKey(),
        q,
        Map.of("proposalId", proposal));
    return view(i, id);
  }

  public Map<String, Object> acceptProposal(String proposal, FulfillmentRequests.Accept q) {
    var i = s.access.current();
    var p =
        s.one("select * from cs_goods_proposal where id=? and entity_id=?", proposal, i.entityId());
    String id = (String) p.get("case_id");
    var g = lock(i, id);
    verify(i, g);
    owner(i, snapshot(g));
    if (prior(g, q.requestKey(), List.of(proposal, q))) return view(i, id);
    version(g, q.expectedVersion());
    p = s.one("select * from cs_goods_proposal where id=?", proposal);
    require(
        p.get("status").equals("PROPUESTA")
            && q.accepted()
            && p.get("content_hash").equals(q.contentHash()),
        "Acepte el contenido exacto de una propuesta vigente");
    s.db.update(
        "update cs_goods_proposal set status='ACEPTADA',accepted_by=?,accepted_at=? where id=?",
        i.accountId(),
        now(),
        proposal);
    p = s.one("select * from cs_goods_proposal where id=?", proposal);
    s.audit.append(
        i.entityId(),
        i.accountId(),
        "GOODS_ACCEPTED",
        anchor(
            proposal,
            digest("CS-GOODS-ACCEPT-1", p, "id", "content_hash", "accepted_by", "accepted_at")));
    event(
        i,
        g,
        "ACEPTAR_AJUSTE",
        0,
        BigDecimal.ZERO,
        "SIM-ACEPTACION",
        q.requestKey(),
        List.of(proposal, q),
        Map.of("proposalId", proposal));
    return view(i, id);
  }

  public Map<String, Object> applyProposal(String proposal, FulfillmentRequests.Command q) {
    var i = admin();
    var p =
        s.one("select * from cs_goods_proposal where id=? and entity_id=?", proposal, i.entityId());
    String id = (String) p.get("case_id");
    var g = lock(i, id);
    verify(i, g);
    if (prior(g, q.requestKey(), List.of(proposal, q))) return view(i, id);
    version(g, q.expectedVersion());
    p = s.one("select * from cs_goods_proposal where id=?", proposal);
    require(
        p.get("status").equals("ACEPTADA") && p.get("accepted_by") != null,
        "Falta aceptación del comercio");
    authority(i, decimal(p, "amount"));
    String kind = (String) p.get("kind"),
        source = (String) p.get("source_id"),
        dispute = (String) p.get("dispute_id");
    BigDecimal amount = decimal(p, "amount");
    validateProposal(g, dispute, kind, source, amount, proposal);
    String sourceKind = kind, sourceId = source, reversal = null;
    BigDecimal delta = amount.negate();
    LocalDate date = today();
    if (kind.equals("COMPENSACION")) sourceId = proposal;
    if (kind.equals("REINTEGRO")) {
      var row = s.one("select payload_json from cs_goods_refund where id=?", source);
      date =
          s.json
              .readValue((String) row.get("payload_json"), RefundBankSimulator.Order.class)
              .valueDate();
    }
    if (kind.equals("REVERSO")) {
      var original = s.one("select * from cs_credit_adjustment where id=?", source);
      sourceKind = (String) original.get("source_kind");
      sourceId = (String) original.get("source_id");
      reversal = source;
      delta = amount;
    }
    BigDecimal net = snapshot(g).principal().add(adjustment(id, null)).add(delta);
    require(
        net.signum() >= 0 && net.compareTo(snapshot(g).principal()) <= 0,
        "Ajuste deja capital fuera del rango original");
    String adjustment = id();
    s.db.update(
        "insert into cs_credit_adjustment values(?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
        adjustment,
        i.entityId(),
        id,
        g.get("credit_id"),
        proposal,
        dispute,
        sourceKind,
        sourceId,
        delta,
        date,
        reversal,
        i.accountId(),
        now(),
        "0".repeat(64));
    seal(i, "cs_credit_adjustment", adjustment);
    s.db.update("update cs_goods_proposal set status='APLICADA' where id=?", proposal);
    if (kind.equals("REVERSO"))
      s.db.update("update cs_goods_dispute set status='ABIERTA' where id=?", dispute);
    event(
        i,
        g,
        "APLICAR_AJUSTE",
        0,
        BigDecimal.ZERO,
        (String) p.get("reason"),
        q.requestKey(),
        List.of(proposal, q),
        Map.of("adjustmentId", adjustment));
    return view(i, id);
  }

  public Map<String, Object> cancelProposal(String proposal, FulfillmentRequests.Command q) {
    var i = admin();
    var p =
        s.one("select * from cs_goods_proposal where id=? and entity_id=?", proposal, i.entityId());
    String id = (String) p.get("case_id");
    var g = lock(i, id);
    verify(i, g);
    if (prior(g, q.requestKey(), List.of(proposal, q))) return view(i, id);
    version(g, q.expectedVersion());
    p = s.one("select * from cs_goods_proposal where id=? and entity_id=?", proposal, i.entityId());
    require(
        Set.of("PROPUESTA", "ACEPTADA").contains(p.get("status")),
        "No se elimina un ajuste aplicado; proponga un reverso");
    s.db.update("update cs_goods_proposal set status='CANCELADA' where id=?", proposal);
    event(
        i,
        g,
        "CANCELAR_PROPUESTA",
        0,
        BigDecimal.ZERO,
        "SIM-CANCELACION",
        q.requestKey(),
        List.of(proposal, q),
        Map.of("proposalId", proposal));
    return view(i, id);
  }

  public Map<String, Object> closeDispute(String dispute, FulfillmentRequests.Command q) {
    var i = admin();
    var d =
        s.one("select * from cs_goods_dispute where id=? and entity_id=?", dispute, i.entityId());
    String id = (String) d.get("case_id");
    var g = lock(i, id);
    verify(i, g);
    if (prior(g, q.requestKey(), List.of(dispute, q))) return view(i, id);
    version(g, q.expectedVersion());
    var x = snapshot(g);
    noPendingReceipts(x, id);
    BigDecimal applied =
        sum("select coalesce(sum(delta),0) from cs_credit_adjustment where dispute_id=?", dispute)
            .negate();
    boolean delivered =
        x.principal().compareTo(accepted(positions(x, id))) == 0
            && refunds(id, false).signum() == 0;
    require(
        applied.compareTo(decimal(d, "amount")) >= 0 || delivered,
        "La disputa conserva diferencia sin resolver o ajuste pendiente");
    s.db.update("update cs_goods_dispute set status='RESUELTA' where id=?", dispute);
    event(
        i,
        g,
        "CERRAR_DISPUTA",
        0,
        BigDecimal.ZERO,
        "SIM-RESOLUCION",
        q.requestKey(),
        List.of(dispute, q),
        Map.of("disputeId", dispute));
    return view(i, id);
  }

  public Map<String, Object> close(String id, FulfillmentRequests.Command q) {
    var i = admin();
    var g = lock(i, id);
    verify(i, g);
    if (prior(g, q.requestKey(), q)) return view(i, id);
    version(g, q.expectedVersion());
    var x = snapshot(g);
    var p = positions(x, id);
    noPendingReceipts(x, id);
    require(
        p.stream().allMatch(z -> z.returned().compareTo(z.returnedToSupplier()) == 0),
        "Retornos físicos pendientes de constancia del proveedor");
    require(
        s.db.queryForObject(
                "select count(*) from cs_goods_dispute where case_id=? and status='ABIERTA'",
                Integer.class,
                id)
            == 0,
        "Disputas abiertas");
    require(
        s.db.queryForObject(
                "select count(*) from cs_goods_refund where case_id=? and status not in"
                    + " ('CONFIRMADO','RECHAZADO','CANCELADO')",
                Integer.class,
                id)
            == 0,
        "Reintegros sin resultado definitivo");
    require(
        s.db.queryForObject(
                "select count(*) from cs_goods_proposal where case_id=? and status in"
                    + " ('PROPUESTA','ACEPTADA')",
                Integer.class,
                id)
            == 0,
        "Adendas pendientes");
    require(
        unresolved(x, id, p).signum() == 0
            && refunds(id, true).add(adjustment(id, "REINTEGRO")).signum() == 0
            && x.principal().add(adjustment(id, null)).compareTo(accepted(p)) == 0,
        "Capital, mercadería y fondos aún no concilian");
    if (x.orderTotal().compareTo(x.principal()) == 0)
      s.db.update(
          "update cs_stock_hold set status='LIBERADA' where order_id=? and revision=? and"
              + " status='FINANCIADA'",
          x.orderId(),
          x.revision());
    event(
        i,
        g,
        "CERRAR_CASO",
        0,
        BigDecimal.ZERO,
        "SIM-CONCILIACION",
        q.requestKey(),
        q,
        Map.of("scope", "SOLO_FINANCIAMIENTO; APORTE_Y_FLETE_SEPARADOS"));
    return view(i, id);
  }
}
