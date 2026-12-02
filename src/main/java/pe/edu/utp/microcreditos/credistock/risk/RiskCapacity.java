package pe.edu.utp.microcreditos.credistock.risk;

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
public class RiskCapacity {
  final CommercialSupport s;
  static final String COMMITTED = "('RESERVADA','EN_ENVIO','INCIERTA','CONSUMIDA')";

  public RiskCapacity(CommercialSupport s) {
    this.s = s;
  }

  Identity admin() {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN");
    s.access.strong(i);
    return i;
  }

  Map<String, Object> pool(Identity i, String id) {
    return s.one(
        "select * from cs_risk_pool where id=? and entity_id=? for update", id, i.entityId());
  }

  Map<String, Object> line(Identity i, String id) {
    return s.one("select * from cs_risk_line where id=? and entity_id=?", id, i.entityId());
  }

  public Map<String, Object> lock(Identity i, String lineId) {
    var line = line(i, lineId);
    pool(i, (String) line.get("pool_id"));
    s.one(
        "select id from cs_commerce where id=? and entity_id=? for update",
        line.get("commerce_id"),
        i.entityId());
    return s.one(
        "select * from cs_risk_line where id=? and entity_id=? for update", lineId, i.entityId());
  }

  // Exclude only explicitly released, unfunded capacity. The original reservation remains
  // the sole exposure source: NEVER add confirmed tranche principal a second time.
  static String conditionalExposure(String alias) {
    return alias + ".amount - coalesce((select sum(x.amount) from cs_conditional_exposure_event x "
        + "join cs_conditional_commitment c on c.id=x.commitment_id and c.entity_id=x.entity_id "
        + "where c.reservation_id=" + alias + ".id and x.kind='LIBERADO'),0)";
  }

  BigDecimal usedLine(String id) {
    return s.db.queryForObject(
        "select coalesce(sum(" + conditionalExposure("r") + "),0) from cs_risk_reservation r where r.line_id=? and r.status in "
            + COMMITTED,
        BigDecimal.class,
        id);
  }

  BigDecimal usedPool(String id) {
    return s.db.queryForObject(
        "select coalesce(sum(" + conditionalExposure("r") + "),0) from cs_risk_reservation r join cs_risk_line l on"
            + " l.id=r.line_id where l.pool_id=? and r.status in "
            + COMMITTED,
        BigDecimal.class,
        id);
  }

  BigDecimal availableLine(Map<String, Object> line) {
    return Boolean.TRUE.equals(line.get("active"))
        ? decimal(line, "limit_amount").subtract(usedLine((String) line.get("id")))
        : BigDecimal.ZERO;
  }

  BigDecimal availablePool(Map<String, Object> pool) {
    return Boolean.TRUE.equals(pool.get("active"))
        ? decimal(pool, "limit_amount").subtract(usedPool((String) pool.get("id")))
        : BigDecimal.ZERO;
  }

  void expire(Identity i, String poolId) {
    // Caller holds pool. Only untouched reservations expire; uncertainty is never released by a
    // timer.
    var rows =
        s.db.queryForList(
            "select r.* from cs_risk_reservation r join cs_risk_line l on l.id=r.line_id where"
                + " l.pool_id=? and r.status='RESERVADA' and r.expires_at<=?"
                + " and not exists (select 1 from cs_conditional_commitment cc where cc.reservation_id=r.id"
                + " and cc.status in ('VIGENTE','PARCIALMENTE_DESEMBOLSADO','TOTALMENTE_DESEMBOLSADO','BLOQUEADO_POR_DISCREPANCIA','CERRADO_CON_REMANENTE_LIBERADO')) order by r.id",
            poolId,
            now());
    for (var r : rows) {
      s.db.update(
          "update cs_risk_reservation set status='EXPIRADA',version=version+1 where id=?",
          r.get("id"));
      event(
          i,
          r,
          "EXPIRADA",
          "SIM-VENCIMIENTO",
          "expiry-" + number(r, "version"),
          s.hash(List.of("EXPIRADA", r.get("id"))));
    }
  }

  void event(
      Identity i, Map<String, Object> r, String next, String evidence, String key, String hash) {
    String id = id();
    s.db.update(
        "insert into cs_risk_reservation_event values(?,?,?,?,?,?,?,?,?,?)",
        id,
        i.entityId(),
        r.get("id"),
        r.get("status"),
        next,
        evidence,
        key,
        hash,
        i.accountId(),
        now());
    s.audit.append(i.entityId(), i.accountId(), "RISK_EXPOSURE_EVENT", id);
  }

  public List<Map<String, Object>> pools() {
    var i = s.access.current();
    if (i.role().equals("COMERCIO")) return List.of();
    var result = new ArrayList<Map<String, Object>>();
    for (var p :
        s.db.queryForList(
            "select p.*,(select coalesce(sum(" + conditionalExposure("r") + "),0) from cs_risk_reservation r join"
                + " cs_risk_line l on l.id=r.line_id where l.pool_id=p.id and r.status in "
                + COMMITTED
                + ") as committed from cs_risk_pool p where p.entity_id=? order by p.id",
            i.entityId())) {
      var r = s.lower(p);
      r.put(
          "available",
          Boolean.TRUE.equals(p.get("active"))
              ? decimal(p, "limit_amount").subtract(decimal(p, "committed"))
              : BigDecimal.ZERO);
      result.add(r);
    }
    return result;
  }

  public List<Map<String, Object>> lines() {
    var i = s.access.current();
    var result = new ArrayList<Map<String, Object>>();
    String sql =
        "select l.*,p.limit_amount as pool_limit,p.active as pool_active,(select"
            + " coalesce(sum(" + conditionalExposure("r") + "),0) from cs_risk_reservation r where r.line_id=l.id and"
            + " r.status in "
            + COMMITTED
            + ") as committed,(select coalesce(sum(" + conditionalExposure("r") + "),0) from cs_risk_reservation r join"
            + " cs_risk_line x on x.id=r.line_id where x.pool_id=p.id and r.status in "
            + COMMITTED
            + ") as pool_used from cs_risk_line l join cs_risk_pool p on p.id=l.pool_id join"
            + " cs_commerce c on c.id=l.commerce_id where l.entity_id=?"
            + (i.role().equals("COMERCIO") ? " and c.owner_account=?" : "")
            + " order by l.id";
    for (var l :
        s.db.queryForList(
            sql,
            i.role().equals("COMERCIO")
                ? new Object[] {i.entityId(), i.accountId()}
                : new Object[] {i.entityId()})) {
      var r = s.lower(l);
      r.put(
          "available",
          Boolean.TRUE.equals(l.get("active")) && Boolean.TRUE.equals(l.get("pool_active"))
              ? decimal(l, "limit_amount")
                  .subtract(decimal(l, "committed"))
                  .min(decimal(l, "pool_limit").subtract(decimal(l, "pool_used")))
              : BigDecimal.ZERO);
      for (String k : List.of("pool_limit", "pool_active", "pool_used")) r.remove(k);
      result.add(r);
    }
    return result;
  }

  public Map<String, Object> createPool(RiskRequests.Pool request) {
    var i = admin();
    String id = id();
    s.db.update(
        "insert into cs_risk_pool values(?,?,?,?,true,0)",
        id,
        i.entityId(),
        request.reference(),
        money(request.limit()));
    s.audit.append(i.entityId(), i.accountId(), "RISK_POOL_CREATED", id);
    return s.lower(pool(i, id));
  }

  public Map<String, Object> createLine(RiskRequests.Line request) {
    var i = admin();
    pool(i, request.poolId());
    s.commerce(i, request.commerceId(), false);
    String id = id();
    s.db.update(
        "insert into cs_risk_line values(?,?,?,?,?,true,0)",
        id,
        i.entityId(),
        request.poolId(),
        request.commerceId(),
        money(request.limit()));
    s.audit.append(i.entityId(), i.accountId(), "RISK_LINE_CREATED", id);
    return s.lower(line(i, id));
  }

  public Map<String, Object> updatePool(String id, RiskRequests.Limit request) {
    var i = admin();
    var p = pool(i, id);
    version(p, request.expectedVersion());
    expire(i, id);
    require(
        request.limit().compareTo(usedPool(id)) >= 0,
        "El fondo no puede quedar por debajo del compromiso vigente");
    s.db.update(
        "update cs_risk_pool set limit_amount=?,active=?,version=version+1 where id=?",
        money(request.limit()),
        request.active(),
        id);
    s.audit.append(i.entityId(), i.accountId(), "RISK_POOL_UPDATED", id);
    return s.lower(pool(i, id));
  }

  public Map<String, Object> updateLine(String id, RiskRequests.Limit request) {
    var i = admin();
    var l = lock(i, id);
    version(l, request.expectedVersion());
    expire(i, (String) l.get("pool_id"));
    require(
        request.limit().compareTo(new BigDecimal("1000000")) <= 0
            && request.limit().compareTo(usedLine(id)) >= 0,
        "Límite de línea inválido o inferior al compromiso vigente");
    s.db.update(
        "update cs_risk_line set limit_amount=?,active=?,version=version+1 where id=?",
        money(request.limit()),
        request.active(),
        id);
    s.audit.append(i.entityId(), i.accountId(), "RISK_LINE_UPDATED", id);
    return s.lower(line(i, id));
  }

  public void grant(RiskRequests.Mandate request) {
    var i = admin();
    require(
        !request.validUntil().isBefore(today())
            && !request.validUntil().isAfter(today().plusYears(1)),
        "Vigencia de facultades hasta un año");
    require(
        s.db.queryForObject(
                "select count(*) from cs_membership m join cs_account a on a.id=m.account_id where"
                    + " m.entity_id=? and m.account_id=? and m.active=true and a.active=true and"
                    + " m.role_name in ('ENTIDAD_ADMIN','ANALISTA')",
                Integer.class,
                i.entityId(),
                request.accountId())
            == 1,
        "El destinatario debe tener un rol de entidad activo");
    s.db.update(
        "delete from cs_risk_mandate where entity_id=? and account_id=?",
        i.entityId(),
        request.accountId());
    s.db.update(
        "insert into cs_risk_mandate values(?,?,?,?,?)",
        i.entityId(),
        request.accountId(),
        request.ceiling(),
        request.validUntil(),
        request.evidenceRef());
    s.audit.append(i.entityId(), i.accountId(), "RISK_MANDATE_GRANTED", request.accountId());
  }

  public List<Map<String, Object>> mandates() {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "AUDITOR");
    return s.lower(
        s.db.queryForList(
            "select * from cs_risk_mandate where entity_id=? order by account_id", i.entityId()));
  }

  public void revoke(String account) {
    var i = admin();
    s.db.update(
        "delete from cs_risk_mandate where entity_id=? and account_id=?", i.entityId(), account);
    s.audit.append(i.entityId(), i.accountId(), "RISK_MANDATE_REVOKED", account);
  }

  public Map<String, Object> expirePool(String id) {
    var i = admin();
    pool(i, id);
    expire(i, id);
    return Map.of("poolId", id, "committed", usedPool(id));
  }

  public Map<String, Object> transition(String id, RiskRequests.Exposure request) {
    return transitionInternal(id, request, false);
  }

  public Map<String, Object> transitionForCredit(String id, RiskRequests.Exposure request) {
    return transitionInternal(id, request, true);
  }

  private Map<String, Object> transitionInternal(
      String id, RiskRequests.Exposure request, boolean managed) {
    var i = admin();
    var r = s.one("select * from cs_risk_reservation where id=? and entity_id=?", id, i.entityId());
    var l = lock(i, (String) r.get("line_id"));
    r = s.one("select * from cs_risk_reservation where id=? for update", id);
    boolean linked =
        s.db.queryForObject(
                "select count(*) from cs_credit_offer where reservation_id=?", Integer.class, id)
            > 0;
    require(s.db.queryForObject(
        "select count(*) from cs_conditional_commitment where reservation_id=?",
        Integer.class,id)==0,
        "Reserva vinculada a compromiso condicionado; use su propio flujo de cancelación");
    require(linked == managed, "Reserva vinculada a oferta: use el flujo de desembolso B07");
    String hash = s.hash(request);
    var old =
        s.db.queryForList(
            "select request_hash from cs_risk_reservation_event where reservation_id=? and"
                + " request_key=?",
            id,
            request.requestKey());
    if (!old.isEmpty()) {
      require(
          hash.equals(old.getFirst().get("request_hash")),
          "Clave de exposición reutilizada con otro contenido");
      return s.lower(r);
    }
    version(r, request.expectedVersion());
    String current = (String) r.get("status"), next;
    switch (request.action()) {
      case ENVIAR_SIMULACION -> {
        require(
            current.equals("RESERVADA") && number(r, "expires_at") > now(),
            "Solo se compromete una reserva vigente");
        require(
            Boolean.TRUE.equals(l.get("active"))
                && Boolean.TRUE.equals(pool(i, (String) l.get("pool_id")).get("active")),
            "Línea o fondo suspendidos");
        next = "EN_ENVIO";
      }
      case RESULTADO_INCIERTO -> {
        require(current.equals("EN_ENVIO"), "Solo un envío puede pasar a incierto");
        next = "INCIERTA";
      }
      case CONFIRMAR_SIMULACION -> {
        require(
            Set.of("EN_ENVIO", "INCIERTA").contains(current),
            "Solo se consume un compromiso enviado");
        next = "CONSUMIDA";
      }
      case FALLO_DEFINITIVO_SIMULACION -> {
        require(
            Set.of("EN_ENVIO", "INCIERTA").contains(current),
            "Requiere resultado definitivo de un envío");
        next = "LIBERADA";
      }
      default -> {
        require(
            current.equals("RESERVADA"), "No se cancela exposición enviada, incierta o consumida");
        next = "LIBERADA";
      }
    }
    s.db.update("update cs_risk_reservation set status=?,version=version+1 where id=?", next, id);
    event(i, r, next, request.evidenceRef(), request.requestKey(), hash);
    return s.lower(s.one("select * from cs_risk_reservation where id=?", id));
  }
}
