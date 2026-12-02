package pe.edu.utp.microcreditos.credistock.servicing;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.*;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import pe.edu.utp.microcreditos.credistock.disbursement.CreditService;
import pe.edu.utp.microcreditos.credistock.finance.FinancialEngine;
import pe.edu.utp.microcreditos.credistock.fulfillment.FulfillmentService;

@Service
@Transactional
public class ServicingService {
  public record Snapshot(
      String policy,
      String creditId,
      String goodsCaseId,
      String commerceId,
      String owner,
      FinancialEngine.Schedule schedule,
      BigDecimal nominalLateRate,
      String conditions) {}

  public record Revision(
        String policy,
        String accountId,
        String sourceHash,
        List<ServicingEngine.Adjustment> adjustments,
        List<ServicingEngine.Payment> payments,
        ServicingEngine.Position position,
        String actor,
        long recordedAt) {}

  final CommercialSupport s;
  final CreditService credit;
  final FulfillmentService goods;

  public ServicingService(CommercialSupport s, CreditService credit, FulfillmentService goods) {
    this.s = s;
    this.credit = credit;
    this.goods = goods;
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
        "Falta evidencia autenticada: " + action);
  }

  String digest(String purpose, Map<String, Object> r, String... fields) {
    var data = new ArrayList<String>();
    data.add(purpose);
    for (var f : fields) data.add(Objects.toString(r.get(f), ""));
    return CryptoSupport.hash(
        Base64.getEncoder().encodeToString(CryptoSupport.canonical(data.toArray(String[]::new))));
  }

  Snapshot snapshot(Map<String, Object> a) {
    require(
        CryptoSupport.hash((String) a.get("snapshot_json")).equals(a.get("snapshot_hash")),
        "Condiciones de seguimiento alteradas");
    var x = s.json.readValue((String) a.get("snapshot_json"), Snapshot.class);
    require(
        ServicingEngine.SUPPORTED_POLICIES.contains(x.policy())
            && x.creditId().equals(a.get("credit_id"))
            && x.goodsCaseId().equals(a.get("goods_case_id"))
            && x.commerceId().equals(a.get("commerce_id"))
            && x.owner().equals(a.get("owner_account")),
        "Identidad del seguimiento inconsistente");
    return x;
  }

  Map<String, Object> scope(Identity i, String id) {
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "AUDITOR", "COMERCIO");
    var a =
        s.one("select * from cs_servicing_account where id=? and entity_id=?", id, i.entityId());
    if (i.role().equals("COMERCIO") && !i.accountId().equals(a.get("owner_account")))
      throw SecurityFault.missing();
    return a;
  }

  Map<String, Object> lock(Identity i, String id) {
    var a = scope(i, id);
    var x = snapshot(a);
    goods.get(x.goodsCaseId());
    return s.one("select * from cs_servicing_account where id=? for update", id);
  }

  List<Map<String, Object>> events(String id) {
    return s.db.queryForList(
        "select * from cs_servicing_event where account_id=? order by sequence_no", id);
  }

  String eventHash(Map<String, Object> e) {
    return digest(
        "CS-SERVICING-EVENT-1",
        e,
        "id",
        "entity_id",
        "account_id",
        "sequence_no",
        "kind",
        "payload_json",
        "request_key",
        "request_hash",
        "actor_id",
        "created_at",
        "previous_hash");
  }

  String entryHash(Map<String, Object> e) {
    return digest(
        "CS-SERVICING-ENTRY-1",
        e,
        "id",
        "entity_id",
        "account_id",
        "revision_id",
        "component",
        "delta",
        "value_date");
  }

  boolean prior(Map<String, Object> a, String key, Object q) {
    var found =
        s.db.queryForList(
            "select request_hash from cs_servicing_event where account_id=? and request_key=?",
            a.get("id"),
            key);
    if (found.isEmpty()) return false;
    require(
        found.getFirst().get("request_hash").equals(s.hash(q)),
        "Clave repetida con otro contenido");
    return true;
  }

  void event(Identity i, Map<String, Object> a, String kind, String key, Object q, Object payload) {
    String id = id();
    long seq = number(a, "version") + 1;
    s.db.update(
        "insert into cs_servicing_event values(?,?,?,?,?,?,?,?,?,?,?,?)",
        id,
        i.entityId(),
        a.get("id"),
        seq,
        kind,
        s.encode(payload),
        key,
        s.hash(q),
        i.accountId(),
        now(),
        a.get("last_hash"),
        "0".repeat(64));
    String hash = eventHash(s.one("select * from cs_servicing_event where id=?", id));
    s.db.update("update cs_servicing_event set event_hash=? where id=?", hash, id);
    s.db.update(
        "update cs_servicing_account set version=?,last_hash=?,status='ACTIVA_SIMULACION' where"
            + " id=?",
        seq,
        hash,
        a.get("id"));
    s.audit.append(
        i.entityId(), i.accountId(), "SERVICE_EVENT", anchor((String) a.get("id"), hash));
  }

  Map<String, BigDecimal> balances(ServicingEngine.Position p) {
    return Map.of(
        "CAPITAL", p.principal(), "INTERES", p.earnedInterest(), "MORA", p.lateInterest());
  }

  List<Map<String, Object>> revisions(String id) {
    return s.db.queryForList(
        "select * from cs_servicing_revision where account_id=? and entity_id=? order by sequence_no", id, s.access.current().entityId());
  }

  // La última revisión debe ser válida: jamás inferir saldo anterior cero si está dañada.
  // La excepción propaga el rollback de la transacción financiera.
  Map<String, BigDecimal> previousRevisionBalances(List<Map<String, Object>> history) {
    var result = new HashMap<String, BigDecimal>();
    for (String component : List.of("CAPITAL", "INTERES", "MORA"))
      result.put(component, new BigDecimal("0.00"));
    if (history.isEmpty()) return result;

    var last = history.getLast();
    String content = (String) last.get("content_json");
    require(content != null && CryptoSupport.hash(content).equals(last.get("content_hash")),
        "Revisión de saldos anterior alterada");
    var revision = s.json.readValue(content, Revision.class);
    require(revision != null && revision.position() != null,
        "Posición financiera anterior inválida");
    result.putAll(balances(revision.position()));
    return result;
  }

  void verify(Identity i, Map<String, Object> a) {
    var x = snapshot(a);
    String id = (String) a.get("id"), hash = (String) a.get("snapshot_hash");
    anchored(i, "SERVICE_OPEN", id, hash);
    long seq = 0;
    boolean accepted = false;
    var revisionIds = new HashSet<String>();
    for (var e : events(id)) {
      require(
          ++seq == number(e, "sequence_no")
              && hash.equals(e.get("previous_hash"))
              && eventHash(e).equals(e.get("event_hash")),
          "Historial de seguimiento alterado");
      hash = (String) e.get("event_hash");
      anchored(i, "SERVICE_EVENT", id, hash);
      var content = s.json.readTree((String) e.get("payload_json"));
      if (e.get("kind").equals("ACEPTAR_POLITICA")) {
        require(
            !accepted
                && e.get("actor_id").equals(x.owner())
                && content.path("contentHash").asString().equals(a.get("snapshot_hash")),
            "Aceptación de política inválida");
        accepted = true;
      } else if (e.get("kind").equals("CONCILIAR_SIN_CAMBIO")) {
        require(
            accepted && revisionIds.contains(content.path("revisionId").asString()),
            "Confirmación sin revisión previa");
      } else if (Set.of("CONCILIAR", "APLICAR_PAGO", "REVERSAR_PAGO", "CORREGIR_FECHA_PAGO").contains(e.get("kind"))) {
        require(accepted, "Evento fuera de secuencia");
        if (content.has("revisionId") && !content.path("revisionId").asText().isBlank()) {
          require(revisionIds.add(content.path("revisionId").asString()), "Revisión duplicada");
        }
      } else if (Set.of("CIERRE_FINANCIERO", "UPGRADE_POLICY").contains(e.get("kind"))) {
        require(accepted, "Evento fuera de secuencia");
      } else {
        throw new SecurityFault(409, "Evento fuera de secuencia");
      }
    }
    require(
        seq == number(a, "version")
            && hash.equals(a.get("last_hash"))
            && s.db.queryForObject(
                    "select count(*) from cs_audit_event where entity_id=? and"
                        + " action_name='SERVICE_EVENT' and resource_id like ?",
                    Long.class,
                    i.entityId(),
                    id + "_%")
                == seq,
        "Historial truncado frente a auditoría");
    require(
        a.get("status").equals(accepted ? "ACTIVA_SIMULACION" : "PROPUESTA"),
        "Estado sin aceptación autenticada");
    var previous = new HashMap<String, BigDecimal>();
    for (String c : List.of("CAPITAL", "INTERES", "MORA")) previous.put(c, new BigDecimal("0.00"));
    long revisionNo = 0;
    LocalDate previousCut = x.schedule().terms().startDate();
    for (var r : revisions(id)) {
      require(
          revisionIds.remove(r.get("id")) && ++revisionNo == number(r, "sequence_no"),
          "Revisión sin evento o fuera de secuencia");
      String h = CryptoSupport.hash((String) r.get("content_json"));
      require(h.equals(r.get("content_hash")), "Revisión de saldos alterada");
      anchored(i, "SERVICE_REVISION", (String) r.get("id"), h);
      var v = s.json.readValue((String) r.get("content_json"), Revision.class);
      var computed =
          v.payments() != null && !v.payments().isEmpty()
              ? ServicingEngine.calculateWithPayments(
                  x.schedule(), v.adjustments(), v.payments(), x.nominalLateRate(), v.position().asOf())
              : ServicingEngine.calculate(
                  x.schedule(), v.adjustments(), x.nominalLateRate(), v.position().asOf());
      require(
          v.actor().equals(r.get("actor_id"))
              && v.recordedAt() == number(r, "created_at")
              && v.policy().equals(x.policy())
              && v.accountId().equals(id)
              && s.hash(List.of(x.goodsCaseId(), v.adjustments())).equals(v.sourceHash())
              && v.sourceHash().equals(r.get("source_hash"))
              && s.hash(computed).equals(s.hash(v.position()))
              && v.position().asOf().equals(((java.sql.Date) r.get("as_of_date")).toLocalDate())
              && !v.position().asOf().isBefore(previousCut),
          "Proyección no corresponde a fuentes y política");
      previousCut = v.position().asOf();
      var expected = balances(computed);
      var entries =
          s.db.queryForList("select * from cs_servicing_entry where revision_id=?", r.get("id"));
      require(entries.size() == 3, "Partidas de proyección incompletas");
      var components = new HashSet<String>();
      for (var e : entries) {
        String component = (String) e.get("component"), eh = entryHash(e);
        require(
            expected.containsKey(component)
                && components.add(component)
                && e.get("account_id").equals(id)
                && e.get("entity_id").equals(i.entityId())
                && e.get("value_date").equals(r.get("as_of_date"))
                && decimal(e, "delta")
                        .compareTo(expected.get(component).subtract(previous.get(component)))
                    == 0
                && eh.equals(e.get("entry_hash")),
            "Partida no concilia con cambio de posición");
        anchored(i, "SERVICE_ENTRY", (String) e.get("id"), eh);
      }
      previous.putAll(expected);
    }
    require(
        revisionIds.isEmpty()
            && s.db.queryForObject(
                    "select count(*) from cs_servicing_entry where account_id=?", Long.class, id)
                == revisionNo * 3,
        "Revisión o partidas eliminadas");
    require(
        s.audit.verify(i.entityId(), s.audit.checkpoint(i.entityId())),
        "Auditoría financiera inválida");
  }

  @SuppressWarnings("unchecked")
  List<ServicingEngine.Adjustment> adjustments(Snapshot x) {
    var g = goods.get(x.goodsCaseId());
    var sequence = new HashMap<String, Long>();
    for (var e : (List<Map<String, Object>>) g.get("history"))
      if (e.get("kind").equals("APLICAR_AJUSTE"))
        sequence.put(
            s.json.readTree((String) e.get("payload_json")).path("adjustmentId").asString(),
            number(e, "sequence_no"));
    var result = new ArrayList<ServicingEngine.Adjustment>();
    for (var a : (List<Map<String, Object>>) g.get("adjustments")) {
      require(sequence.containsKey(a.get("id")), "Ajuste sin evento de origen");
      result.add(
          new ServicingEngine.Adjustment(
              (String) a.get("id"),
              decimal(a, "delta"),
              ((java.sql.Date) a.get("value_date")).toLocalDate(),
              (String) a.get("reversal_of"),
              sequence.get(a.get("id"))));
    }
    result.sort(Comparator.comparingLong(ServicingEngine.Adjustment::sequence));
    return List.copyOf(result);
  }

  public List<Map<String, Object>> candidates() {
    var i = s.access.current();
    if (!i.role().equals("ENTIDAD_ADMIN")) return List.of();
    return s.lower(
        s.db.queryForList(
            "select c.id,c.credit_number from cs_originated_credit c join cs_goods_case g on"
                + " g.credit_id=c.id where c.entity_id=? and c.status='ACTIVO_SIMULACION' and not"
                + " exists(select 1 from cs_servicing_account a where a.credit_id=c.id) order by"
                + " c.credit_number",
            i.entityId()));
  }

  public List<Map<String, Object>> list() {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "AUDITOR", "COMERCIO");
    return s.lower(
        s.db.queryForList(
            "select id,credit_id,commerce_id,status,version from cs_servicing_account where entity_id=?"
                + (i.role().equals("COMERCIO") ? " and owner_account=?" : "")
                + " order by id",
            i.role().equals("COMERCIO")
                ? new Object[] {i.entityId(), i.accountId()}
                : new Object[] {i.entityId()}));
  }

  @SuppressWarnings("unchecked")
  public Map<String, Object> open(ServicingRequests.Open q) {
    var i = admin();
    var basis = credit.fulfillmentBasis(q.creditId());
    var contract = (CreditService.Contract) basis.get("contract");
    var g =
        s.one(
            "select id from cs_goods_case where credit_id=? and entity_id=?",
            q.creditId(),
            i.entityId());
    goods.get((String) g.get("id"));
    var old =
        s.db.queryForList("select * from cs_servicing_account where credit_id=?", q.creditId());
    if (!old.isEmpty()) {
      require(
          snapshot(old.getFirst()).nominalLateRate().compareTo(q.nominalLateRate()) == 0,
          "Ya existe política para este crédito; no se sobrescribe");
      return view(i, (String) old.getFirst().get("id"));
    }
    var x =
        new Snapshot(
            ServicingEngine.POLICY,
            q.creditId(),
            (String) g.get("id"),
            contract.commerceId(),
            (String) basis.get("owner"),
            contract.schedule(),
            q.nominalLateRate(),
            "SIMULACION EXCLUSIVA. ACT/360; TEA contractual sobre capital pendiente sin capitalizar"
                + " intereses impagos entre periodos. Mora nominal simple sobre capital vencido;"
                + " sin penalidad ni cargos. Ajustes B08 por fecha valor: vencido antiguo primero y"
                + " futuro proporcional, preservando fechas; reversos restauran asignación"
                + " original. Cortes futuros son escenarios. No se presumen pagos al vencer cuotas."
                + " Política desde inicio solo para ensayo; no modifica contrato real. B09A no"
                + " cobra ni admite pagos, no recalcula cuota total/TCEA ni libera"
                + " disponibilidad.");
    ServicingEngine.calculate(
        x.schedule(), List.of(), x.nominalLateRate(), x.schedule().terms().startDate());
    String id = id(), json = s.encode(x), hash = CryptoSupport.hash(json);
    s.db.update(
        "insert into cs_servicing_account values(?,?,?,?,?,?,?,?,'PROPUESTA',0,?)",
        id,
        i.entityId(),
        q.creditId(),
        x.commerceId(),
        x.owner(),
        x.goodsCaseId(),
        json,
        hash,
        hash);
    s.audit.append(i.entityId(), i.accountId(), "SERVICE_OPEN", anchor(id, hash));
    return view(i, id);
  }

  Map<String, Object> view(Identity i, String id) {
    var a = lock(i, id);
    verify(i, a);
    var x = snapshot(a);
    var current = adjustments(x);
    String source = s.hash(List.of(x.goodsCaseId(), current));
    var result = s.lower(a);
    result.remove("snapshot_json");
    result.put("conditions", x);
    result.put("owner", i.accountId().equals(x.owner()));
    var history = revisions(id);
    result.put("revisionCount", history.size());
    result.put("sourceHash", source);
    result.put("sourceAdjustmentCount", current.size());
    if (history.isEmpty()) {
      result.put("reconciliationState", "SIN_CONCILIAR");
      result.put("position", null);
    } else {
      var r = history.getLast();
      result.put(
          "reconciliationState",
          source.equals(r.get("source_hash")) ? "CONCILIADO_AL_CORTE" : "AJUSTES_B08_PENDIENTES");
      result.put(
          "position", s.json.readValue((String) r.get("content_json"), Revision.class).position());
    }
    result.put("revisions", s.lower(history));
    result.put(
        "entries",
        s.lower(
            s.db.queryForList(
                "select e.* from cs_servicing_entry e join cs_servicing_revision r on"
                    + " r.id=e.revision_id where e.account_id=? order by r.sequence_no,e.component",
                id)));
    result.put(
        "notice",
        "Posición de simulación sin pagos registrados. Los vencimientos no amortizan capital. La"
            + " disponibilidad sigue conservadora; pagos, prepagos y cierre financiero continúan"
            + " pendientes en B09.");
    return result;
  }

  public Map<String, Object> get(String id) {
    return view(s.access.current(), id);
  }

  public Map<String, Object> accept(String id, ServicingRequests.Accept q) {
    var i = s.access.current();
    var a = lock(i, id);
    verify(i, a);
    s.access.role(i, "COMERCIO");
    if (!i.accountId().equals(a.get("owner_account"))) throw SecurityFault.denied();
    if (prior(a, q.requestKey(), q)) return view(i, id);
    version(a, q.expectedVersion());
    require(
        a.get("status").equals("PROPUESTA")
            && q.accepted()
            && q.contentHash().equals(a.get("snapshot_hash")),
        "Acepte las condiciones exactas de simulación");
    event(i, a, "ACEPTAR_POLITICA", q.requestKey(), q, Map.of("contentHash", q.contentHash()));
    return view(i, id);
  }


  @Transactional
  public Map<String, Object> upgradePolicy(String id, ServicingRequests.UpgradePolicy q) {
    var i = admin();
    var a = lock(i, id);
    verify(i, a);
    if (prior(a, q.requestKey(), q)) return view(i, id);
    version(a, q.expectedVersion());
    var x = snapshot(a);
    require(ServicingEngine.SUPPORTED_POLICIES.contains(q.targetPolicy()), "Política destino no soportada");
    require(!x.policy().equals(q.targetPolicy()), "La cuenta ya tiene la política solicitada");
    
    var updated = new Snapshot(
        q.targetPolicy(),
        x.creditId(),
        x.goodsCaseId(),
        x.commerceId(),
        x.owner(),
        x.schedule(),
        x.nominalLateRate(),
        x.conditions()
    );
    
    String newJson = s.encode(updated);
    String newHash = CryptoSupport.hash(newJson);
    s.db.update("update cs_servicing_account set snapshot_json=?, snapshot_hash=? where id=? and entity_id=?",
        newJson, newHash, id, i.entityId());
        
    event(i, a, "UPGRADE_POLICY", q.requestKey(), q, Map.of("oldPolicy", x.policy(), "newPolicy", q.targetPolicy()));
    return view(i, id);
  }

  public ServicingEngine.Position preview(String id, LocalDate asOf) {
    var i = s.access.current();
    var a = lock(i, id);
    verify(i, a);
    var x = snapshot(a);
    
      var previousPays = s.db.queryForList("select * from cs_payment_application where account_id=? and entity_id=? and reversed=false order by created_at", id, i.entityId());
      var payments = new java.util.ArrayList<ServicingEngine.Payment>();
      for (var p : previousPays) {
         payments.add(new ServicingEngine.Payment((String)p.get("id"), decimal(p, "amount"), ((java.sql.Date)p.get("value_date")).toLocalDate(), (String)p.get("choice"), number(p, "created_at")));
      }
      return ServicingEngine.calculateWithPayments(x.schedule(), adjustments(x), payments, x.nominalLateRate(), asOf);

  }

  public Map<String, Object> reconcile(String id, ServicingRequests.Reconcile q) {
    var i = admin();
    var a = lock(i, id);
    verify(i, a);
    if (prior(a, q.requestKey(), q)) return view(i, id);
    version(a, q.expectedVersion());
    require(
        a.get("status").equals("ACTIVA_SIMULACION"),
        "Falta aceptación de condiciones de seguimiento");
    var x = snapshot(a);
    var history = revisions(id);
    var changes = adjustments(x);
    String source = s.hash(List.of(x.goodsCaseId(), changes));
    require(
        source.equals(q.sourceHash()),
        "Los ajustes cambiaron; revise la fuente antes de conciliar");
    if (!history.isEmpty()) {
      var last = history.getLast();
      LocalDate previous = ((java.sql.Date) last.get("as_of_date")).toLocalDate();
      require(
          !q.asOf().isBefore(previous),
          "No retroceda el corte persistido; use vista previa para fechas anteriores");
      if (q.asOf().equals(previous) && source.equals(last.get("source_hash"))) {
        event(
            i, a, "CONCILIAR_SIN_CAMBIO", q.requestKey(), q, Map.of("revisionId", last.get("id")));
        return view(i, id);
      }
    }
    
    var previousPays = s.db.queryForList("select * from cs_payment_application where account_id=? and entity_id=? and reversed=false order by created_at", id, i.entityId());
    var payments = new java.util.ArrayList<ServicingEngine.Payment>();
    for (var p : previousPays) {
       payments.add(new ServicingEngine.Payment((String)p.get("id"), decimal(p, "amount"), ((java.sql.Date)p.get("value_date")).toLocalDate(), (String)p.get("choice"), number(p, "created_at")));
    }
    var position = ServicingEngine.calculateWithPayments(x.schedule(), changes, payments, x.nominalLateRate(), q.asOf());

    var m =
        s.one(
            "select * from cs_risk_mandate where entity_id=? and account_id=?",
            i.entityId(),
            i.accountId());
    require(
        decimal(m, "ceiling").compareTo(x.schedule().terms().principal()) >= 0
            && !((java.sql.Date) m.get("valid_until")).toLocalDate().isBefore(today()),
        "Facultad insuficiente o vencida para conciliar el crédito");
    long recordedAt = now();
    var revision =
        new Revision(x.policy(), id, source, changes, payments, position, i.accountId(), recordedAt);
    String revisionId = id(), json = s.encode(revision), hash = CryptoSupport.hash(json);
    s.db.update(
        "insert into cs_servicing_revision values(?,?,?,?,?,?,?,?,?,?)",
        revisionId,
        i.entityId(),
        id,
        history.size() + 1,
        q.asOf(),
        source,
        json,
        hash,
        i.accountId(),
        recordedAt);
    s.audit.append(i.entityId(), i.accountId(), "SERVICE_REVISION", anchor(revisionId, hash));
    var previous = new HashMap<String, BigDecimal>();
    for (String component : List.of("CAPITAL", "INTERES", "MORA"))
      previous.put(component, new BigDecimal("0.00"));
    if (!history.isEmpty())
      previous.putAll(
          balances(
              s.json
                  .readValue((String) history.getLast().get("content_json"), Revision.class)
                  .position()));
    for (var component : balances(position).entrySet()) {
      String entry = id();
      s.db.update(
          "insert into cs_servicing_entry values(?,?,?,?,?,?,?,?)",
          entry,
          i.entityId(),
          id,
          revisionId,
          component.getKey(),
          component.getValue().subtract(previous.get(component.getKey())),
          q.asOf(),
          "0".repeat(64));
      String h = entryHash(s.one("select * from cs_servicing_entry where id=?", entry));
      s.db.update("update cs_servicing_entry set entry_hash=? where id=?", h, entry);
      s.audit.append(i.entityId(), i.accountId(), "SERVICE_ENTRY", anchor(entry, h));
    }
    event(i, a, "CONCILIAR", q.requestKey(), q, Map.of("revisionId", revisionId));
    return view(i, id);
  }

  public Map<String, Object> apply(String id, ServicingRequests.Apply q) {
    var i = admin();
    var a = lock(i, id);
    verify(i, a);
    if (prior(a, q.requestKey(), q)) return view(i, id);
    version(a, q.expectedVersion());
    require(a.get("status").equals("ACTIVA_SIMULACION"), "El crédito debe estar en simulación activa");

    var matches = s.db.queryForList("select * from cs_receipt_event where kind='MATCH' and bank_ref=? order by sequence_no desc", q.receiptRef());
    require(!matches.isEmpty(), "Abono no encontrado o no conciliado");
    var match = matches.getFirst();
    var matchPayload = s.json.readTree((String) match.get("payload_json"));
    require(id.equals(matchPayload.path("servicingId").asString()), "Abono no asignado a este crédito");

    var bankEvents = s.db.queryForList("select * from cs_receipt_event where kind='BANK' and bank_ref=? order by sequence_no desc", q.receiptRef());
    var bank = bankEvents.getFirst();
    require(bank.get("event_hash").equals(q.receiptHash()), "El abono fue modificado o el hash no coincide");
    
    var bankPayload = s.json.readTree((String) bank.get("payload_json"));
    require(bankPayload.path("state").asString().equals("CONFIRMADO"), "El abono debe estar CONFIRMADO");
    BigDecimal bankAmount = new BigDecimal(bankPayload.path("amount").asString());
    var previousAppsTotal = s.db.queryForList("select applied from cs_payment_application where entity_id=? and receipt_ref=? and reversed=false", i.entityId(), q.receiptRef());
    BigDecimal usedAmount = BigDecimal.ZERO;
    for (var app : previousAppsTotal) {
        BigDecimal amt = (BigDecimal) app.get("applied");
        if (amt != null) usedAmount = usedAmount.add(amt);
    }
    BigDecimal unapplied = bankAmount.subtract(usedAmount);
    require(q.amount().compareTo(unapplied) <= 0, "El importe supera el remanente disponible del abono");
    LocalDate bankDate = LocalDate.parse(bankPayload.path("valueDate").asString());
    require(bankDate.equals(q.valueDate()), "La fecha valor no coincide");
    
    var x = snapshot(a);
    
    var payId = id();
    s.db.update("insert into cs_payment_application (id, entity_id, account_id, receipt_ref, receipt_hash, amount, applied, remainder, value_date, third_party, choice, request_key, request_hash, actor_id, created_at) values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
        payId, i.entityId(), id, q.receiptRef(), q.receiptHash(), 
        q.amount(), new BigDecimal("0.00"), q.amount(), q.valueDate(), 
        bankPayload.path("thirdParty").asBoolean(false), q.choice(),
        q.requestKey(), s.hash(q), i.accountId(), now());

    var history = revisions(id);
    var changes = adjustments(x);
    
    var previousPays = s.db.queryForList("select * from cs_payment_application where account_id=? and entity_id=? and reversed=false order by created_at", id, s.access.current().entityId());
    var payments = new ArrayList<ServicingEngine.Payment>();
    for (var p : previousPays) {
       payments.add(new ServicingEngine.Payment((String)p.get("id"), decimal(p, "amount"), ((java.sql.Date)p.get("value_date")).toLocalDate(), (String)p.get("choice"), number(p, "created_at")));
    }
    
    LocalDate asOfDate = q.valueDate();
    if (!history.isEmpty()) {
      LocalDate lastDate = ((java.sql.Date) history.getLast().get("as_of_date")).toLocalDate();
      if (lastDate.isAfter(asOfDate)) asOfDate = lastDate;
    }

    var position = ServicingEngine.calculateWithPayments(x.schedule(), changes, payments, x.nominalLateRate(), asOfDate);
    
    ServicingEngine.AllocationResult alloc = null;
    for (var res : position.appliedPayments()) {
        if (res.paymentId().equals(payId)) {
            alloc = res;
            break;
        }
    }
    
    if (alloc != null) {
      BigDecimal appliedTotal = alloc.moraApplied().add(alloc.interestApplied()).add(alloc.capitalApplied());
      s.db.update("update cs_payment_application set applied=?, remainder=? where id=?", appliedTotal, alloc.remainder(), payId);
      for (var line : alloc.lines()) {
        String allocId = id();
        s.db.update("insert into cs_payment_allocation (id, entity_id, application_id, component, installment_no, amount, value_date, entry_hash) values(?,?,?,?,?,?,?,?)",
            allocId, i.entityId(), payId, line.component(), line.installmentNo(), line.amount(), q.valueDate(), "0".repeat(64));
        String eh = digest("CS-PAYMENT-ALLOC-1", s.one("select * from cs_payment_allocation where id=?", allocId), "id", "entity_id", "application_id", "component", "amount", "value_date");
        s.db.update("update cs_payment_allocation set entry_hash=? where id=?", eh, allocId);
      }
    }
    
    String revisionId = id();
    event(i, a, "APLICAR_PAGO", q.requestKey(), q, Map.of("applicationId", payId, "revisionId", revisionId));

    String source = s.hash(List.of(x.goodsCaseId(), changes));
    long recordedAt = now();
    var revision = new Revision(x.policy(), id, source, changes, payments, position, i.accountId(), recordedAt);
    String json = s.encode(revision), hash = CryptoSupport.hash(json);
    s.db.update("insert into cs_servicing_revision values(?,?,?,?,?,?,?,?,?,?)",
        revisionId, i.entityId(), id, history.size() + 1, asOfDate, source, json, hash, i.accountId(), recordedAt);
    s.audit.append(i.entityId(), i.accountId(), "SERVICE_REVISION", anchor(revisionId, hash));
    
    var previousBal = new HashMap<String, BigDecimal>();
    for (String component : List.of("CAPITAL", "INTERES", "MORA")) previousBal.put(component, new BigDecimal("0.00"));
    if (!history.isEmpty()) {
      previousBal.putAll(balances(s.json.readValue((String) history.getLast().get("content_json"), Revision.class).position()));
    }
    for (var component : balances(position).entrySet()) {
      String entry = id();
      s.db.update("insert into cs_servicing_entry values(?,?,?,?,?,?,?,?)",
          entry, i.entityId(), id, revisionId, component.getKey(), component.getValue().subtract(previousBal.get(component.getKey())), asOfDate, "0".repeat(64));
      String eh = entryHash(s.one("select * from cs_servicing_entry where id=?", entry));
      s.db.update("update cs_servicing_entry set entry_hash=? where id=?", eh, entry);
      s.audit.append(i.entityId(), i.accountId(), "SERVICE_ENTRY", anchor(entry, eh));
    }
    
    return view(i, id);
  }

  public Map<String, Object> close(String id, ServicingRequests.Close q) {
    var i = admin();
    var a = lock(i, id);
    verify(i, a);
    if (prior(a, q.requestKey(), q)) return view(i, id);
    version(a, q.expectedVersion());
    
    var history = revisions(id);
    require(!history.isEmpty(), "No hay cortes financieros");
    var lastRev = s.json.readValue((String) history.getLast().get("content_json"), Revision.class);
    require(ServicingEngine.canClose(lastRev.position()), "El saldo debe ser exactamente cero para cerrar");
    
    s.db.update("update cs_servicing_account set status='CANCELADO_SIMULACION' where id=?", id);
    s.db.update("update cs_originated_credit set status='CERRADO_SIMULACION' where id=?", a.get("credit_id"));
    s.db.update("update cs_risk_reservation set status='LIBERADA' where credit_id=?", a.get("credit_id"));
    
    String closureId = id();
    s.db.update("insert into cs_credit_closure (id, entity_id, account_id, credit_id, type, details_json, closure_hash, actor_id, created_at) values(?,?,?,?,?,?,?,?,?)",
        closureId, i.entityId(), id, a.get("credit_id"), "CANCELACION", "{}", "0".repeat(64), i.accountId(), now());
        
    event(i, a, "CIERRE_FINANCIERO", q.requestKey(), q, Map.of("closureId", closureId));
    return view(i, id);
  }

  public List<Map<String, Object>> payments(String id) {
    var i = admin();
    return s.db.queryForList("select id, receipt_ref, amount, applied, remainder, value_date, choice, reversed from cs_payment_application where account_id=? and entity_id=? order by created_at desc", id, i.entityId());
  }

  public List<Map<String, Object>> schedules(String id) {
    var i = admin();
    return s.db.queryForList("select version_no, trigger_id, tcea, created_at from cs_schedule_version where account_id=? and entity_id=? order by version_no desc", id, i.entityId());
  }

  public Map<String, Object> regularizationInfo(String id) {
    var i = admin();
    var history = revisions(id);
    if (history.isEmpty()) return Map.of("overduePrincipal", 0, "lateInterest", 0, "totalToRegularize", 0);
    try {
      var lastRev = s.json.readValue((String) history.getLast().get("content_json"), Revision.class);
      var p = lastRev.position();
      return Map.of(
          "asOf", p.asOf(),
          "overduePrincipal", p.overduePrincipal(),
          "lateInterest", p.lateInterest(),
          "totalToRegularize", p.overduePrincipal().add(p.lateInterest())
      );
    } catch(Exception e) { throw new RuntimeException(e); }
  }

  public Map<String, Object> reversePayment(String id, ServicingRequests.Reverse q) {
    var i = admin();
    var a = lock(i, id);
    verify(i, a);
    if (prior(a, q.requestKey(), q)) return view(i, id);
    version(a, q.expectedVersion());
    require(a.get("status").equals("ACTIVA_SIMULACION"), "El crédito debe estar en simulación activa");
    
    var payment = s.db.queryForList("select * from cs_payment_application where id=? and account_id=?", q.applicationId(), id);
    require(!payment.isEmpty(), "Pago no encontrado");
    require(!Boolean.TRUE.equals(payment.getFirst().get("reversed")), "El pago ya está reversado");
    
    s.db.update("update cs_payment_application set reversed=true, reversed_at=?, reverse_reason=? where id=?", now(), q.reason(), q.applicationId());
    
    var x = snapshot(a);
    var history = revisions(id);
    var changes = adjustments(x);
    
    var previousPays = s.db.queryForList("select * from cs_payment_application where account_id=? and entity_id=? and reversed=false order by created_at", id, s.access.current().entityId());
    var payments = new ArrayList<ServicingEngine.Payment>();
    for (var p : previousPays) {
       payments.add(new ServicingEngine.Payment((String)p.get("id"), decimal(p, "amount"), ((java.sql.Date)p.get("value_date")).toLocalDate(), (String)p.get("choice"), number(p, "created_at")));
    }
    
    LocalDate asOfDate = LocalDate.now();
    if (!history.isEmpty()) {
      LocalDate lastDate = ((java.sql.Date) history.getLast().get("as_of_date")).toLocalDate();
      if (lastDate.isAfter(asOfDate)) asOfDate = lastDate;
    }
    var position = ServicingEngine.calculateWithPayments(x.schedule(), changes, payments, x.nominalLateRate(), asOfDate); 
    
    String revisionId = id();
    event(i, a, "REVERSAR_PAGO", q.requestKey(), q, Map.of("applicationId", q.applicationId(), "revisionId", revisionId));
    
    String source = s.hash(List.of(x.goodsCaseId(), changes));
    long recordedAt = now();
    var revision = new Revision(x.policy(), id, source, changes, payments, position, i.accountId(), recordedAt);
    String json = s.encode(revision), hash = CryptoSupport.hash(json);
    s.db.update("insert into cs_servicing_revision values(?,?,?,?,?,?,?,?,?,?)",
        revisionId, i.entityId(), id, history.size() + 1, asOfDate, source, json, hash, i.accountId(), recordedAt);
    s.audit.append(i.entityId(), i.accountId(), "SERVICE_REVISION", anchor(revisionId, hash));
    
    var previousBal = previousRevisionBalances(history);
    for (var component : balances(position).entrySet()) {
      String entry = id();
      s.db.update("insert into cs_servicing_entry values(?,?,?,?,?,?,?,?)",
          entry, i.entityId(), id, revisionId, component.getKey(), component.getValue().subtract(previousBal.get(component.getKey())), asOfDate, "0".repeat(64));
      String eh = entryHash(s.one("select * from cs_servicing_entry where id=?", entry));
      s.db.update("update cs_servicing_entry set entry_hash=? where id=?", eh, entry);
      s.audit.append(i.entityId(), i.accountId(), "SERVICE_ENTRY", anchor(entry, eh));
    }
    
    return view(i, id);
  }

  public Map<String, Object> correctDate(String id, ServicingRequests.CorrectDate q) {
    var i = admin();
    var a = lock(i, id);
    verify(i, a);
    if (prior(a, q.requestKey(), q)) return view(i, id);
    version(a, q.expectedVersion());
    require(a.get("status").equals("ACTIVA_SIMULACION"), "El crédito debe estar en simulación activa");
    
    var payment = s.db.queryForList("select * from cs_payment_application where id=? and account_id=?", q.applicationId(), id);
    require(!payment.isEmpty(), "Pago no encontrado");
    require(!Boolean.TRUE.equals(payment.getFirst().get("reversed")), "El pago está reversado, no se puede corregir la fecha");
    
    java.sql.Date originalDate = (java.sql.Date) payment.getFirst().get("value_date");
    s.db.update("update cs_payment_application set value_date=?, original_value_date=?, corrected_at=?, correction_reason=? where id=?", 
        q.newDate(), originalDate, now(), q.reason(), q.applicationId());
        
    var x = snapshot(a);
    var history = revisions(id);
    var changes = adjustments(x);
    
    var previousPays = s.db.queryForList("select * from cs_payment_application where account_id=? and entity_id=? and reversed=false order by created_at", id, s.access.current().entityId());
    var payments = new java.util.ArrayList<ServicingEngine.Payment>();
    for (var p : previousPays) {
       payments.add(new ServicingEngine.Payment((String)p.get("id"), decimal(p, "amount"), ((java.sql.Date)p.get("value_date")).toLocalDate(), (String)p.get("choice"), number(p, "created_at")));
    }
    
    LocalDate asOfDate = q.newDate();
    if (!history.isEmpty()) {
      LocalDate lastDate = ((java.sql.Date) history.getLast().get("as_of_date")).toLocalDate();
      if (lastDate.isAfter(asOfDate)) asOfDate = lastDate;
    }
    var position = ServicingEngine.calculateWithPayments(x.schedule(), changes, payments, x.nominalLateRate(), asOfDate); 
    
    String revisionId = id();
    event(i, a, "CORREGIR_FECHA_PAGO", q.requestKey(), q, java.util.Map.of("applicationId", q.applicationId(), "originalDate", originalDate.toLocalDate(), "revisionId", revisionId));
    
    String source = s.hash(java.util.List.of(x.goodsCaseId(), changes));
    long recordedAt = now();
    var revision = new Revision(x.policy(), id, source, changes, payments, position, i.accountId(), recordedAt);
    String json = s.encode(revision), hash = pe.edu.utp.microcreditos.credistock.CryptoSupport.hash(json);
    s.db.update("insert into cs_servicing_revision values(?,?,?,?,?,?,?,?,?,?)",
        revisionId, i.entityId(), id, history.size() + 1, asOfDate, source, json, hash, i.accountId(), recordedAt);
    s.audit.append(i.entityId(), i.accountId(), "SERVICE_REVISION", anchor(revisionId, hash));
    
    var previousBal = previousRevisionBalances(history);
    for (var component : balances(position).entrySet()) {
        String entry = id();
        s.db.update("insert into cs_servicing_entry values(?,?,?,?,?,?,?,?)",
            entry, i.entityId(), id, revisionId, component.getKey(), component.getValue().subtract(previousBal.get(component.getKey())), asOfDate, "0".repeat(64));
        String eh = entryHash(s.one("select * from cs_servicing_entry where id=?", entry));
        s.db.update("update cs_servicing_entry set entry_hash=? where id=?", eh, entry);
        s.audit.append(i.entityId(), i.accountId(), "SERVICE_ENTRY", anchor(entry, eh));
    }
    
    return view(i, id);
  }
}
