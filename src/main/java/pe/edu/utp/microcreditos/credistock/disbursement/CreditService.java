package pe.edu.utp.microcreditos.credistock.disbursement;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.*;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import pe.edu.utp.microcreditos.credistock.finance.FinancialEngine;
import pe.edu.utp.microcreditos.credistock.risk.*;

@Service
@Transactional
public class CreditService {
  public static final String POLICY = "CS-ORIGIN-SIM-1";

  /** Scope-checked internal bridge for paid-order servicing, including a suspended supplier. */
  public Map<String, Object> fulfillmentBasis(String creditId) {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "AUDITOR", "COMERCIO");
    var credit =
        s.one(
            "select * from cs_originated_credit where id=? and entity_id=?",
            creditId,
            i.entityId());
    var o =
        s.one(
            "select * from cs_credit_offer where id=? and entity_id=?",
            credit.get("offer_id"),
            i.entityId());
    var contract = contract(o);
    var order =
        s.one(
            "select * from cs_commercial_order where id=? and entity_id=?",
            contract.orderId(),
            i.entityId());
    var commerce = s.commerce(i, contract.commerceId(), false);
    if (i.role().equals("COMERCIO")
        && !i.accountId().equals(commerce.get("owner_account"))
        && !s.operator(i, (String) order.get("supplier_id"))) throw SecurityFault.missing();
    var r = s.one("select * from cs_risk_reservation where id=?", o.get("reservation_id"));
    capacity.lock(i, (String) r.get("line_id"));
    lockStock(o);
    o = s.one("select * from cs_credit_offer where id=? for update", o.get("id"));
    verify(i, o);
    require(
        credit.get("status").equals("ACTIVO_SIMULACION"),
        "Se requiere desembolso confirmado para atender mercadería financiada");
    var pay =
        s.one(
            "select * from cs_payment_outbox where offer_id=? and status='CONFIRMADO'",
            o.get("id"));
    var result = new LinkedHashMap<String, Object>();
    result.put("credit", s.lower(credit));
    result.put("offer", s.lower(o));
    result.put("contract", contract);
    result.put("order", s.lower(order));
    result.put("payment", s.lower(pay));
    result.put("owner", commerce.get("owner_account"));
    var evaluation = s.one("select * from cs_risk_evaluation where id=?", contract.evaluationId());
    require(
        CryptoSupport.hash((String) evaluation.get("snapshot_json"))
            .equals(evaluation.get("snapshot_hash")),
        "Fotografía comercial alterada");
    anchored(
        i, "RISK_EVALUATED", contract.evaluationId(), (String) evaluation.get("snapshot_hash"));
    var historical = s.json.readTree((String) evaluation.get("snapshot_json"));
    require(
        historical.path("businessFingerprint").asString().equals(contract.businessFingerprint()),
        "Fotografía no corresponde al contrato");
    result.put("historicalRevision", historical.path("orderRevision"));
    result.put(
        "authorization",
        s.lower(
            s.one(
                "select * from cs_credit_authorization where id=?", pay.get("authorization_id"))));
    return result;
  }

  void lockStock(Map<String, Object> offer) {
    var i = s.access.current();
    var c = contract(offer);
    var order =
        s.one(
            "select * from cs_commercial_order where id=? and entity_id=?",
            c.orderId(),
            i.entityId());
    s.supplier(i, (String) order.get("supplier_id"), false);
    s.one("select id from cs_commercial_order where id=? for update", c.orderId());
  }

  void financedStock(Map<String, Object> offer, boolean release) {
    var c = contract(offer);
    s.db.update(
        "update cs_stock_hold set status=? where order_id=? and status=?",
        release ? "LIBERADA" : "FINANCIADA",
        c.orderId(),
        release ? "FINANCIADA" : "ACTIVA");
  }

  public record Contract(
      String policy,
      String mode,
      String entityId,
      String commerceId,
      String evaluationId,
      String reservationId,
      String orderId,
      String accountId,
      String accountDigest,
      String businessFingerprint,
      FinancialEngine.Schedule schedule,
      long expiresAt,
      String effectiveness,
      String acceptanceMechanism) {}

  final CommercialSupport s;
  final RiskEvaluation risk;
  final RiskCapacity capacity;
  final BankSimulator bank;

  public CreditService(
      CommercialSupport s, RiskEvaluation risk, RiskCapacity capacity, BankSimulator bank) {
    this.s = s;
    this.risk = risk;
    this.capacity = capacity;
    this.bank = bank;
  }

  Identity admin() {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN");
    s.access.strong(i);
    return i;
  }

  Map<String, Object> row(Identity i, String id) {
    var o =
        s.one(
            "select o.* from cs_credit_offer o join cs_commerce c on c.id=o.commerce_id where"
                + " o.id=? and o.entity_id=?"
                + (i.role().equals("COMERCIO") ? " and c.owner_account=?" : ""),
            i.role().equals("COMERCIO")
                ? new Object[] {id, i.entityId(), i.accountId()}
                : new Object[] {id, i.entityId()});
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "COMERCIO", "AUDITOR");
    return o;
  }

  Map<String, Object> lock(Identity i, String id, boolean current) {
    var o = row(i, id);
    var r =
        s.one(
            "select * from cs_risk_reservation where id=? and entity_id=?",
            o.get("reservation_id"),
            i.entityId());
    capacity.lock(i, (String) r.get("line_id"));
    if (current) {
      var basis = risk.offerBasis((String) o.get("evaluation_id"));
      Contract c = contract(o);
      require(
          c.businessFingerprint().equals(basis.fingerprint())
              && c.accountDigest().equals(basis.accountDigest()),
          "Pedido o beneficiario cambiaron; renueve las autorizaciones afectadas");
    }
    return s.one(
        "select * from cs_credit_offer where id=? and entity_id=? for update", id, i.entityId());
  }

  Contract contract(Map<String, Object> o) {
    require(
        CryptoSupport.hash((String) o.get("contract_json")).equals(o.get("contract_hash")),
        "Contenido de oferta alterado");
    Contract c = s.json.readValue((String) o.get("contract_json"), Contract.class);
    require(
        POLICY.equals(c.policy())
            && "SIMULACION".equals(c.mode())
            && c.entityId().equals(o.get("entity_id"))
            && c.expiresAt() == number(o, "expires_at")
            && c.commerceId().equals(o.get("commerce_id"))
            && c.reservationId().equals(o.get("reservation_id"))
            && c.evaluationId().equals(o.get("evaluation_id")),
        "Contexto contractual inválido");
    return c;
  }

  String anchor(String id, String hash) {
    return id
        + "_"
        + Base64.getUrlEncoder().withoutPadding().encodeToString(HexFormat.of().parseHex(hash));
  }

  String digest(Map<String, Object> row, String... fields) {
    var values = new ArrayList<String>();
    values.add("CS-ORIGIN-EVIDENCE-1");
    for (String f : fields) values.add(Objects.toString(row.get(f), ""));
    return CryptoSupport.hash(
        Base64.getEncoder().encodeToString(CryptoSupport.canonical(values.toArray(String[]::new))));
  }

  String acceptanceHash(Map<String, Object> a) {
    return digest(
        a,
        "offer_id",
        "entity_id",
        "actor_id",
        "contract_hash",
        "accepted_at",
        "request_key",
        "request_hash",
        "declaration");
  }

  String authorizationHash(Map<String, Object> a) {
    return digest(
        a,
        "id",
        "entity_id",
        "offer_id",
        "payload_hash",
        "actor_id",
        "mandate_json",
        "expires_at",
        "request_key",
        "request_hash",
        "created_at");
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
        "Falta evidencia autenticada de " + action);
  }

  void verify(Identity i, Map<String, Object> o) {
    String id = (String) o.get("id");
    contract(o);
    anchored(i, "CREDIT_OFFER", id, (String) o.get("contract_hash"));
    var accepted = s.db.queryForList("select * from cs_credit_acceptance where offer_id=?", id);
    require(!o.get("status").equals("ACEPTADA") || accepted.size() == 1, "Aceptación ausente");
    for (var a : accepted) {
      require(
          a.get("contract_hash").equals(o.get("contract_hash")), "Aceptación de otro contenido");
      anchored(i, "CREDIT_ACCEPTED", id, acceptanceHash(a));
    }
    for (var a : s.db.queryForList("select * from cs_credit_authorization where offer_id=?", id)) {
      require(
          CryptoSupport.hash((String) a.get("payload_json")).equals(a.get("payload_hash")),
          "Instrucción alterada");
      anchored(i, "CREDIT_AUTHORIZED", id, authorizationHash(a));
    }
    for (var e :
        s.db.queryForList(
            "select e.* from cs_credit_entry e join cs_originated_credit c on c.id=e.credit_id"
                + " where c.offer_id=?",
            id)) {
      String h =
          digest(
              e,
              "id",
              "entity_id",
              "credit_id",
              "outbox_id",
              "component",
              "amount",
              "value_date",
              "external_ref");
      require(h.equals(e.get("entry_hash")), "Movimiento de capital alterado");
      anchored(i, "CREDIT_CAPITAL", (String) e.get("credit_id"), h);
    }
    int authCount =
        s.db.queryForObject(
            "select count(*) from cs_credit_authorization where offer_id=?", Integer.class, id);
    require(
        s.db.queryForObject(
                "select count(*) from cs_audit_event where entity_id=? and"
                    + " action_name='CREDIT_ACCEPTED' and resource_id like ?",
                Integer.class,
                i.entityId(),
                id + "_%")
            == accepted.size(),
        "Aceptación truncada");
    require(
        s.db.queryForObject(
                "select count(*) from cs_audit_event where entity_id=? and"
                    + " action_name='CREDIT_AUTHORIZED' and resource_id like ?",
                Integer.class,
                i.entityId(),
                id + "_%")
            == authCount,
        "Autorización truncada");
    var credits = s.db.queryForList("select * from cs_originated_credit where offer_id=?", id);
    require(credits.size() == accepted.size(), "Crédito y aceptación inconsistentes");
    require(
        s.db.queryForObject(
                "select count(*) from cs_payment_outbox where offer_id=?", Integer.class, id)
            == authCount,
        "Outbox truncado");
    for (var credit : credits) {
      int entries =
          s.db.queryForObject(
              "select count(*) from cs_credit_entry where credit_id=?",
              Integer.class,
              credit.get("id"));
      require(
          s.db.queryForObject(
                  "select count(*) from cs_audit_event where entity_id=? and"
                      + " action_name='CREDIT_CAPITAL' and resource_id like ?",
                  Integer.class,
                  i.entityId(),
                  credit.get("id") + "_%")
              == entries,
          "Capital truncado frente a auditoría");
      require(
          (credit.get("status").equals("ACTIVO_SIMULACION") ? 1 : 0) == entries,
          "Capital y estado del crédito inconsistentes");
    }
    require(
        s.audit.verify(i.entityId(), s.audit.checkpoint(i.entityId())),
        "Auditoría de originación inválida");
  }

  Map<String, Object> reservation(Map<String, Object> o) {
    return s.one(
        "select * from cs_risk_reservation where id=? for update", o.get("reservation_id"));
  }

  void validOffer(Map<String, Object> o) {
    require(
        !o.get("status").equals("CANCELADA") && number(o, "expires_at") > now(),
        "Oferta vencida o cancelada");
  }

  void mandate(Identity i, String actor, BigDecimal amount) {
    var m =
        s.one(
            "select m.* from cs_risk_mandate m join cs_account a on a.id=m.account_id join"
                + " cs_membership r on r.account_id=a.id and r.entity_id=m.entity_id where"
                + " m.entity_id=? and m.account_id=? and a.active=true and r.active=true and"
                + " r.role_name='ENTIDAD_ADMIN'",
            i.entityId(),
            actor);
    require(
        decimal(m, "ceiling").compareTo(amount) >= 0
            && !((java.sql.Date) m.get("valid_until")).toLocalDate().isBefore(today()),
        "Facultad de fondos insuficiente o vencida");
  }

  void move(Map<String, Object> o, RiskRequests.ExposureAction action, String key) {
    var r = reservation(o);
    capacity.transitionForCredit(
        (String) r.get("id"),
        new RiskRequests.Exposure(number(r, "version"), action, "SIM-B07-" + action.name(), key));
  }

  public Map<String, Object> issue(CreditRequests.Offer request) {
    var i = admin();
    var old =
        s.db.queryForList(
            "select * from cs_credit_offer where entity_id=? and request_key=?",
            i.entityId(),
            request.requestKey());
    if (!old.isEmpty()) {
      require(
          s.hash(request).equals(old.getFirst().get("request_hash")),
          "Clave de oferta con otro contenido");
      return view(i, (String) old.getFirst().get("id"));
    }
    var basis = risk.offerBasis(request.evaluationId());
    require(
        basis.schedule().terms().upfrontCost().signum() == 0,
        "B07 no cobra costos iniciales: use un escenario sin cargo inicial");
    var r =
        s.one(
            "select * from cs_risk_reservation where evaluation_id=? and entity_id=? for update",
            request.evaluationId(),
            i.entityId());
    require(
        r.get("status").equals("RESERVADA") && number(r, "expires_at") > now(),
        "Requiere reserva intacta vigente");
    require(
        s.db.queryForObject(
                "select count(*) from cs_credit_offer where reservation_id=?",
                Integer.class,
                r.get("id"))
            == 0,
        "La reserva ya tiene una oferta");
    require(
        s.db.queryForObject("select count(*) from cs_conditional_commitment where reservation_id=?",Integer.class,r.get("id"))==0,
        "La reserva ya respalda un compromiso condicionado");
    require(
        basis.schedule().terms().startDate().equals(today()),
        "B07 requiere oferta y envío en la fecha de inicio del cronograma");
    long expiry =
        Math.min(
            number(r, "expires_at"),
            today().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli());
    Contract c =
        new Contract(
            POLICY,
            "SIMULACION",
            i.entityId(),
            basis.commerceId(),
            request.evaluationId(),
            (String) r.get("id"),
            basis.orderId(),
            basis.accountId(),
            basis.accountDigest(),
            basis.fingerprint(),
            basis.schedule(),
            expiry,
            "CAPITAL_SOLO_TRAS_CONFIRMACION_BANCARIA; FECHA_VALOR_IGUAL_AL_INICIO_ACORDADO;"
                + " SIN_MORA_AUTOMATICA",
            "SESION_DEL_TITULAR_MAS_CONFIRMACION_EXPLICITA_DEL_HASH; NO_FIRMA_DIGITAL_DEL_CLIENTE");
    String id = id(), content = s.encode(c), hash = CryptoSupport.hash(content);
    s.db.update(
        "insert into cs_credit_offer values(?,?,?,?,?,?,?,?,'OFERTADA',0,?,?,?,?)",
        id,
        i.entityId(),
        request.evaluationId(),
        r.get("id"),
        basis.commerceId(),
        content,
        hash,
        expiry,
        request.requestKey(),
        s.hash(request),
        i.accountId(),
        now());
    s.audit.append(i.entityId(), i.accountId(), "CREDIT_OFFER", anchor(id, hash));
    return view(i, id);
  }

  public List<Map<String, Object>> list() {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "AUDITOR", "COMERCIO");
    return s.lower(
        s.db.queryForList(
            "select o.id,o.evaluation_id,o.status,o.expires_at,o.created_at from cs_credit_offer o"
                + " join cs_commerce c on c.id=o.commerce_id where o.entity_id=?"
                + (i.role().equals("COMERCIO") ? " and c.owner_account=?" : "")
                + " order by o.created_at desc limit 200",
            i.role().equals("COMERCIO")
                ? new Object[] {i.entityId(), i.accountId()}
                : new Object[] {i.entityId()}));
  }

  public Map<String, Object> get(String id) {
    return view(s.access.current(), id);
  }

  Map<String, Object> view(Identity i, String id) {
    var o = lock(i, id, false);
    verify(i, o);
    var result = s.lower(o);
    result.remove("request_hash");
    result.put(
        "servicingCases",
        s.lower(
            s.db.queryForList(
                "select id from cs_goods_case where credit_id in (select id from"
                    + " cs_originated_credit where offer_id=?)",
                id)));
    result.put("contract", contract(o));
    result.put(
        "acceptance",
        s.lower(
            s.db.queryForList(
                "select actor_id,contract_hash,accepted_at,declaration from cs_credit_acceptance"
                    + " where offer_id=?",
                id)));
    result.put(
        "credit",
        s.lower(s.db.queryForList("select * from cs_originated_credit where offer_id=?", id)));
    result.put(
        "payment",
        s.lower(
            s.db.queryForList(
                "select id,status,attempts,external_ref,last_error,version from cs_payment_outbox"
                    + " where offer_id=?",
                id)));
    result.put(
        "entries",
        s.lower(
            s.db.queryForList(
                "select e.* from cs_credit_entry e join cs_originated_credit c on c.id=e.credit_id"
                    + " where c.offer_id=?",
                id)));
    result.put("reservation", s.lower(reservation(o)));
    result.put("integrity", "AUDIT_ANCHORED_SIMULATION");
    result.put(
        "notice",
        "Simulación sin dinero real. Aceptación de sesión no equivale a firma digital. Capital solo"
            + " tras confirmación bancaria conciliada.");
    return result;
  }

  public Map<String, Object> accept(String id, CreditRequests.Accept request) {
    var i = s.access.current();
    s.access.role(i, "COMERCIO");
    var o = lock(i, id, false);
    var old = s.db.queryForList("select * from cs_credit_acceptance where offer_id=?", id);
    if (!old.isEmpty()) {
      require(
          old.getFirst().get("request_key").equals(request.requestKey())
              && old.getFirst().get("request_hash").equals(s.hash(request)),
          "Aceptación ya registrada con otro contenido");
      return view(i, id);
    }
    o = lock(i, id, true);
    verify(i, o);
    version(o, request.expectedVersion());
    validOffer(o);
    var r = reservation(o);
    require(
        r.get("status").equals("RESERVADA") && number(r, "expires_at") > now(),
        "Reserva no disponible para aceptación");
    require(
        request.accepted() && request.contractHash().equals(o.get("contract_hash")),
        "Debe aceptar el contenido exacto mostrado");
    s.db.update(
        "insert into cs_credit_acceptance values(?,?,?,?,?,?,?,?)",
        id,
        i.entityId(),
        i.accountId(),
        request.contractHash(),
        now(),
        request.requestKey(),
        s.hash(request),
        "Acepto explícitamente el contenido de esta oferta de SIMULACION identificado por su"
            + " hash.");
    // Counter is allocated after acceptance, never used as permission to disburse.
    s.one("select id from cs_entity where id=? for update", i.entityId());
    if (s.db.queryForObject(
            "select count(*) from cs_credit_counter where entity_id=?", Integer.class, i.entityId())
        == 0) s.db.update("insert into cs_credit_counter values(?,1)", i.entityId());
    long n =
        number(
            s.one("select * from cs_credit_counter where entity_id=? for update", i.entityId()),
            "next_number");
    s.db.update(
        "update cs_credit_counter set next_number=next_number+1 where entity_id=?", i.entityId());
    Contract c = contract(o);
    s.db.update(
        "insert into cs_originated_credit values(?,?,?,?,'PENDIENTE_DESEMBOLSO',?,'PEN',null,?)",
        id(),
        i.entityId(),
        id,
        "CS-SIM-" + String.format(Locale.ROOT, "%08d", n),
        c.schedule().terms().principal(),
        now());
    s.db.update("update cs_credit_offer set status='ACEPTADA',version=version+1 where id=?", id);
    s.audit.append(
        i.entityId(),
        i.accountId(),
        "CREDIT_ACCEPTED",
        anchor(
            id, acceptanceHash(s.one("select * from cs_credit_acceptance where offer_id=?", id))));
    return view(i, id);
  }

  public Map<String, Object> authorize(String id, CreditRequests.Command request) {
    var i = admin();
    var o = lock(i, id, false);
    var old = s.db.queryForList("select * from cs_credit_authorization where offer_id=?", id);
    if (!old.isEmpty()) {
      require(
          old.getFirst().get("request_key").equals(request.requestKey())
              && old.getFirst().get("request_hash").equals(s.hash(request)),
          "Autorización ya registrada con otro contenido");
      return view(i, id);
    }
    o = lock(i, id, true);
    verify(i, o);
    version(o, request.expectedVersion());
    validOffer(o);
    require(
        o.get("status").equals("ACEPTADA"), "El titular debe aceptar antes de autorizar fondos");
    Contract c = contract(o);
    mandate(i, i.accountId(), c.schedule().terms().principal());
    var credit = s.one("select * from cs_originated_credit where offer_id=?", id);
    String auth = id(), out = id(), instruction = id();
    var t =
        new BankSimulator.Transfer(
            i.entityId(),
            instruction,
            (String) credit.get("id"),
            c.orderId(),
            c.accountId(),
            c.accountDigest(),
            c.schedule().terms().principal(),
            "PEN",
            c.schedule().terms().startDate(),
            (String) o.get("contract_hash"));
    var m =
        s.lower(
            s.one(
                "select * from cs_risk_mandate where entity_id=? and account_id=?",
                i.entityId(),
                i.accountId()));
    s.db.update(
        "insert into cs_credit_authorization values(?,?,?,?,?,?,?,?,?,?,?)",
        auth,
        i.entityId(),
        id,
        s.encode(t),
        s.hash(t),
        i.accountId(),
        s.encode(m),
        number(o, "expires_at"),
        request.requestKey(),
        s.hash(request),
        now());
    move(o, RiskRequests.ExposureAction.ENVIAR_SIMULACION, "authorize-" + auth);
    financedStock(o, false);
    s.db.update(
        "insert into cs_payment_outbox values(?,?,?,?,?,'LISTO',0,0,null,null,0)",
        out,
        i.entityId(),
        auth,
        id,
        instruction);
    s.db.update("update cs_credit_offer set version=version+1 where id=?", id);
    s.audit.append(
        i.entityId(),
        i.accountId(),
        "CREDIT_AUTHORIZED",
        anchor(
            id,
            authorizationHash(s.one("select * from cs_credit_authorization where id=?", auth))));
    return view(i, id);
  }

  public Map<String, Object> cancel(String id, CreditRequests.Command request) {
    var i = admin();
    var o = lock(i, id, false);
    lockStock(o);
    verify(i, o);
    if (o.get("status").equals("CANCELADA")) {
      anchored(i, "CREDIT_CANCELLED", id, s.hash(request));
      return view(i, id);
    }
    version(o, request.expectedVersion());
    var pending =
        s.db.queryForList("select * from cs_payment_outbox where offer_id=? for update", id);
    if (!pending.isEmpty()) {
      var out = pending.getFirst();
      require(
          out.get("status").equals("LISTO") && number(out, "attempts") == 0,
          "No cancelar una instrucción potencialmente enviada");
      move(o, RiskRequests.ExposureAction.FALLO_DEFINITIVO_SIMULACION, "cancel-unsent-" + id);
      s.db.update(
          "update cs_payment_outbox set"
              + " status='CANCELADO',last_error='CANCELACION_ANTES_DEL_PRIMER_ENVIO',version=version+1"
              + " where id=?",
          out.get("id"));
    }
    var r = reservation(o);
    if (r.get("status").equals("RESERVADA"))
      move(o, RiskRequests.ExposureAction.CANCELAR, "cancel-" + id);
    else
      require(
          Set.of("EXPIRADA", "LIBERADA").contains(r.get("status")),
          "No se puede cancelar exposición comprometida");
    financedStock(o, true);
    s.db.update("update cs_credit_offer set status='CANCELADA',version=version+1 where id=?", id);
    s.db.update("update cs_originated_credit set status='CANCELADO' where offer_id=?", id);
    s.audit.append(i.entityId(), i.accountId(), "CREDIT_CANCELLED", anchor(id, s.hash(request)));
    return view(i, id);
  }

  Map<String, Object> outbox(Identity i, String id) {
    return s.one("select * from cs_payment_outbox where id=? and entity_id=?", id, i.entityId());
  }

  public String instruction(String id) {
    var i = admin();
    var out = outbox(i, id);
    row(i, (String) out.get("offer_id"));
    return (String) out.get("instruction_key");
  }

  public String offerForPayment(String id) {
    var i = admin();
    return (String) outbox(i, id).get("offer_id");
  }

  public BankSimulator.Transfer prepare(String id, boolean retry, boolean absentAtBank) {
    var i = admin();
    var out = outbox(i, id);
    var o = lock(i, (String) out.get("offer_id"), false);
    out = s.one("select * from cs_payment_outbox where id=? for update", id);
    if (!retry && !out.get("status").equals("LISTO")) return null;
    if (retry)
      require(
          out.get("status").equals("INCIERTO")
              && absentAtBank
              && number(out, "lease_until") <= now()
              && number(out, "attempts") < 3,
          "Reintento requiere ausencia consultada, espera cumplida y menos de tres intentos");
    o = lock(i, (String) o.get("id"), true);
    verify(i, o);
    validOffer(o);
    var a = s.one("select * from cs_credit_authorization where id=?", out.get("authorization_id"));
    require(number(a, "expires_at") > now(), "Autorización de fondos vencida");
    var t = s.json.readValue((String) a.get("payload_json"), BankSimulator.Transfer.class);
    require(
        t.instructionKey().equals(out.get("instruction_key"))
            && t.contractHash().equals(o.get("contract_hash"))
            && t.valueDate().equals(today()),
        "Instrucción o fecha contractual no vigente");
    mandate(i, (String) a.get("actor_id"), t.amount());
    var r = reservation(o);
    var line = capacity.lock(i, (String) r.get("line_id"));
    require(
        Boolean.TRUE.equals(line.get("active"))
            && Boolean.TRUE.equals(
                s.one("select active from cs_risk_pool where id=?", line.get("pool_id"))
                    .get("active")),
        "Fondo o línea suspendidos");
    require(
        Set.of("EN_ENVIO", "INCIERTA").contains(r.get("status")),
        "Reserva fuera de estado de envío");
    s.db.update(
        "update cs_payment_outbox set"
            + " status='EN_PROCESO',attempts=attempts+1,lease_until=?,last_error=null,version=version+1"
            + " where id=?",
        now() + 30000,
        id);
    s.audit.append(i.entityId(), i.accountId(), "PAYMENT_ATTEMPT", id);
    return t;
  }

  public Map<String, Object> receive(String id, BankSimulator.Receipt receipt) {
    var i = admin();
    var out = outbox(i, id);
    var o = lock(i, (String) out.get("offer_id"), false);
    lockStock(o);
    out = s.one("select * from cs_payment_outbox where id=? for update", id);
    verify(i, o);
    if (receipt == null) {
      if (!Set.of("CONFIRMADO", "RECHAZADO", "DISCREPANCIA", "CANCELADO")
          .contains(out.get("status"))) {
        require(!out.get("status").equals("LISTO"), "Instrucción aún no enviada");
        s.db.update(
            "update cs_payment_outbox set"
                + " status='INCIERTO',last_error='SIN_RESULTADO_CONFIRMADO',version=version+1 where"
                + " id=?",
            id);
        if (reservation(o).get("status").equals("EN_ENVIO"))
          move(o, RiskRequests.ExposureAction.RESULTADO_INCIERTO, "unknown-" + id);
      }
      return view(i, (String) o.get("id"));
    }
    require(
        !out.get("status").equals("CANCELADO"), "La instrucción fue cancelada antes de enviarse");
    require(bank.authentic(receipt), "Respuesta bancaria no autenticada");
    var a = s.one("select * from cs_credit_authorization where id=?", out.get("authorization_id"));
    require(
        receipt.transfer().entityId().equals(i.entityId())
            && receipt.transfer().instructionKey().equals(out.get("instruction_key")),
        "Respuesta de otra instrucción");
    // Hash only receipt semantics: key rotation may change its authentication wrapper.
    String receiptHash =
        s.hash(
            List.of(
                receipt.eventId(),
                receipt.transfer(),
                receipt.externalRef(),
                receipt.status(),
                receipt.version()));
    var old =
        s.db.queryForList(
            "select * from cs_payment_inbox where entity_id=? and event_id=?",
            i.entityId(),
            receipt.eventId());
    if (!old.isEmpty()) {
      require(
          old.getFirst().get("receipt_hash").equals(receiptHash)
              && old.getFirst().get("outbox_id").equals(id),
          "Evento repetido con contenido distinto");
      return view(i, (String) o.get("id"));
    }
    s.db.update(
        "insert into cs_payment_inbox values(?,?,?,?,?,?)",
        receipt.eventId(),
        i.entityId(),
        id,
        s.encode(receipt),
        receiptHash,
        now());
    String next;
    if (!s.hash(receipt.transfer()).equals(a.get("payload_hash"))) next = "DISCREPANCIA";
    else if (receipt.status().equals("PENDIENTE")) next = "INCIERTO";
    else {
      require(
          Set.of("CONFIRMADO", "RECHAZADO").contains(receipt.status()),
          "Estado bancario no reconocido");
      next = receipt.status();
    }
    if (Set.of("CONFIRMADO", "RECHAZADO").contains(out.get("status"))) {
      // A delayed pending event cannot rewind a definitive result.
      require(
          next.equals(out.get("status")) || receipt.status().equals("PENDIENTE"),
          "Resultado definitivo contradictorio");
      return view(i, (String) o.get("id"));
    }
    require(
        !out.get("status").equals("LISTO"), "No aplicar resultados a instrucciones no enviadas");
    if (next.equals("CONFIRMADO")) {
      var credit =
          s.one("select * from cs_originated_credit where offer_id=? for update", o.get("id"));
      require(
          credit.get("status").equals("PENDIENTE_DESEMBOLSO"),
          "Crédito fuera de estado de activación");
      var t = receipt.transfer();
      String entryId = id();
      var e = new LinkedHashMap<String, Object>();
      e.put("id", entryId);
      e.put("entity_id", i.entityId());
      e.put("credit_id", credit.get("id"));
      e.put("outbox_id", id);
      e.put("component", "CAPITAL");
      e.put("amount", money(t.amount()));
      e.put("value_date", java.sql.Date.valueOf(t.valueDate()));
      e.put("external_ref", receipt.externalRef());
      String hash =
          digest(
              e,
              "id",
              "entity_id",
              "credit_id",
              "outbox_id",
              "component",
              "amount",
              "value_date",
              "external_ref");
      s.db.update(
          "insert into cs_credit_entry values(?,?,?,?,?,?,?,?,?)",
          entryId,
          i.entityId(),
          credit.get("id"),
          id,
          "CAPITAL",
          money(t.amount()),
          t.valueDate(),
          receipt.externalRef(),
          hash);
      s.db.update(
          "update cs_originated_credit set status='ACTIVO_SIMULACION',effective_date=? where id=?",
          t.valueDate(),
          credit.get("id"));
      move(o, RiskRequests.ExposureAction.CONFIRMAR_SIMULACION, "confirmed-" + id);
      s.audit.append(
          i.entityId(), i.accountId(), "CREDIT_CAPITAL", anchor((String) credit.get("id"), hash));
    } else if (next.equals("RECHAZADO")) {
      move(o, RiskRequests.ExposureAction.FALLO_DEFINITIVO_SIMULACION, "rejected-" + id);
      financedStock(o, true);
      s.db.update("update cs_originated_credit set status='FALLIDO' where offer_id=?", o.get("id"));
    } else if (reservation(o).get("status").equals("EN_ENVIO"))
      move(o, RiskRequests.ExposureAction.RESULTADO_INCIERTO, "unknown-" + id);
    s.db.update(
        "update cs_payment_outbox set status=?,external_ref=?,last_error=?,version=version+1 where"
            + " id=?",
        next,
        receipt.externalRef(),
        next.equals("DISCREPANCIA") ? "DATOS_BANCARIOS_NO_COINCIDEN" : null,
        id);
    s.audit.append(i.entityId(), i.accountId(), "PAYMENT_RECEIVED", anchor(id, receiptHash));
    return view(i, (String) o.get("id"));
  }
}
