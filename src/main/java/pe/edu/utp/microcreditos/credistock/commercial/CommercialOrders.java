package pe.edu.utp.microcreditos.credistock.commercial;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialRequests.*;
import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.*;
import tools.jackson.databind.JsonNode;

@Service
@Transactional
public class CommercialOrders {
  private final CommercialSupport s;

  public CommercialOrders(CommercialSupport s) {
    this.s = s;
  }

  private boolean admin(Identity i) {
    return Set.of("ENTIDAD_ADMIN", "ANALISTA").contains(i.role());
  }

  private void owner(Identity i, Map<String, Object> order) {
    if (!s.fixtureFlow()) s.access.role(i,"COMERCIO");
    s.commerce(i, (String) order.get("commerce_id"), true);
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "COMERCIO");
  }

  /** Supplier first, then order/products: all stock mutations share this lock order. */
  private Map<String, Object> order(Identity i, String id, boolean write) {
    if (write) s.requireOrderFlow();
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "COMERCIO");
    var r = s.one("select * from cs_commercial_order where id=? and entity_id=?", id, i.entityId());
    if (!s.fixtureFlow() && !admin(i)) {
      s.realActor(i);
      require(REAL_POLICY.equals(revision(r).get("policy_id")),"Pedido histórico de laboratorio no disponible para operación real");
    }
    if (!admin(i) && !s.operator(i, (String) r.get("supplier_id"))) {
      var c = s.commerce(i, (String) r.get("commerce_id"), false);
      if (!i.accountId().equals(c.get("owner_account"))) throw SecurityFault.missing();
    }
    if (write) {
      s.supplier(i, (String) r.get("supplier_id"), false);
      r =
          s.one(
              "select * from cs_commercial_order where id=? and entity_id=? for update",
              id,
              i.entityId());
      s.realActor(i);
      require(s.orderPolicy().equals(revision(r).get("policy_id")),
          "No se puede continuar una operación de otra naturaleza");
    }
    return r;
  }

  private Map<String, Object> revision(Map<String, Object> order) {
    return s.one(
        "select * from cs_order_revision where order_id=? and revision=?",
        order.get("id"),
        order.get("current_revision"));
  }

  private void expected(Map<String, Object> order, long revision) {
    require(
        number(order, "current_revision") == revision, "La revisión cambió; vuelva a consultar");
  }

  private Map<String, Object> profile(Identity i, String commerce) {
    s.commerce(i, commerce, true);
    s.activeOrderCommerce(i, commerce);
    var p =
        s.one(
            "select * from cs_commerce_profile where commerce_id=? and entity_id=? for update",
            commerce,
            i.entityId());
    require(
        s.representationStatus().equals(p.get("representation_status")),
        "Representación del comercio pendiente");
    return p;
  }

  private void currentTerms(
      Identity i, Map<String, Object> order, Map<String, Object> revision, boolean catalog) {
    s.activeOrderCommerce(i, (String) order.get("commerce_id"));
    var supplier = s.supplier(i, (String) order.get("supplier_id"), true);
    require(
        number(supplier, "version") == number(revision, "supplier_version")
            && supplier.get("current_account_id").equals(revision.get("account_id")),
        "Cambió el proveedor o su cuenta: revise y confirme de nuevo");
    var p =
        s.one(
            "select * from cs_commerce_profile where commerce_id=? and entity_id=? for update",
            order.get("commerce_id"),
            i.entityId());
    require(
        s.representationStatus().equals(p.get("representation_status"))
            && number(p, "version") == number(revision, "commerce_version"),
        "Cambió la representación; revise el pedido");
    if (catalog)
      for (JsonNode line : s.json.readTree((String) revision.get("snapshot_json")).path("lines")) {
        var product =
            s.one(
                "select * from cs_catalog_item where id=? and entity_id=? and supplier_id=?",
                line.path("productId").asString(),
                i.entityId(),
                order.get("supplier_id"));
        s.requireReviewedItem(i,product,(String)order.get("supplier_id"));
        require(
            number(product, "version") == line.path("catalogVersion").asLong()
                && number(product, "valid_until") > now(),
            "Cambió o venció el catálogo; cree otra revisión");
      }
  }

  private void saveRevision(
      Identity i,
      String id,
      long revision,
      Order request,
      Map<String, Object> supplier,
      Map<String, Object> profile) {
    if (!s.fixtureFlow()) require(request.declaredContribution().signum()==0 && request.shipping().signum()==0,
        "Pedido real inicial sin aportes, financiamiento ni envío cotizado");
    Set<String> ids = new HashSet<>();
    List<Map<String, Object>> lines = new ArrayList<>();
    BigDecimal total = money(request.shipping()), eligible = money(BigDecimal.ZERO);
    for (var input :
        request.lines().stream().sorted(Comparator.comparing(OrderLine::productId)).toList()) {
      require(ids.add(input.productId()), "No repita el producto en varias líneas");
      var product =
          s.one(
              "select * from cs_catalog_item where id=? and entity_id=? and supplier_id=? for"
                  + " update",
              input.productId(),
              i.entityId(),
              request.supplierId());
      s.requireReviewedItem(i,product,request.supplierId());
      version(product, input.catalogVersion());
      require(number(product, "valid_until") > now(), "Precio o stock fuera de vigencia");
      require(
          input.presentation().equals(product.get("presentation")),
          "La presentación no coincide con el catálogo");
      if (!input.presentation().equals("UNIDAD") || product.get("base_unit").equals("NIU"))
        require(
            input.quantity().stripTrailingZeros().scale() <= 0,
            "Esta presentación requiere cantidades enteras");
      var calculated =
          OrderMath.line(
              input.quantity(),
              decimal(product, "units_per_pack"),
              decimal(product, "price_net"),
              decimal(product, "tax_rate"),
              decimal(product, "discount_rate"),
              (Boolean) product.get("eligible"));
      // Drafts do not reserve stock, but a real draft may not claim more than currently available.
      if (!s.fixtureFlow()) s.requireAvailable(i,input.productId(),calculated.baseQuantity());
      Map<String, Object> line = new LinkedHashMap<>();
      line.put("productId", input.productId());
      line.put("catalogVersion", input.catalogVersion());
      line.put("sku", product.get("sku"));
      line.put("name", product.get("display_name"));
      line.put("baseUnit", product.get("base_unit"));
      line.put("presentation", product.get("presentation"));
      line.put("unitsPerPack", product.get("units_per_pack"));
      line.put("quantity", input.quantity());
      line.put("unitPriceNet", product.get("price_net"));
      line.put("taxRate", product.get("tax_rate"));
      line.put("discountRate", product.get("discount_rate"));
      line.put("priceValidUntil", product.get("valid_until"));
      line.put("calculation", calculated);
      lines.add(line);
      total = total.add(calculated.total());
      eligible = eligible.add(calculated.eligible());
    }
    require(
        request.declaredContribution().compareTo(total) <= 0, "Aporte declarado superior al total");
    Map<String, Object> snapshot =
        Map.of(
            "policy",
            s.orderPolicy(),
            "currency",
            "PEN",
            "lines",
            lines,
            "shippingEligible",
            false,
            "taxIncludedInEligibleLines",
            true,
            "simulation",
            s.fixtureFlow());
    s.db.update(
        "insert into"
            + " cs_order_revision(order_id,revision,entity_id,supplier_version,account_id,commerce_version,declared_contribution,shipping,total,eligible_total,policy_id,snapshot_json,created_at)"
            + " values(?,?,?,?,?,?,?,?,?,?,?,?,?)",
        id,
        revision,
        i.entityId(),
        supplier.get("version"),
        supplier.get("current_account_id"),
        profile.get("version"),
        request.declaredContribution(),
        request.shipping(),
        total,
        eligible,
        s.orderPolicy(),
        s.encode(snapshot),
        now());
    int n = 0;
    for (var l : lines) {
      var c = (OrderMath.Line) l.get("calculation");
      s.db.update(
          "insert into cs_order_line values(?,?,?,?,?,?,?,?,?,?)",
          id,
          revision,
          ++n,
          l.get("productId"),
          l.get("quantity"),
          c.baseQuantity(),
          c.net(),
          c.tax(),
          c.total(),
          c.eligible());
    }
  }

  public Map<String, Object> create(Order request) {
    s.requireOrderFlow();
    var i = s.access.current();
    s.realActor(i);
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "COMERCIO");
    if (!s.fixtureFlow()) s.access.role(i,"COMERCIO");
    if (!s.fixtureFlow()) s.one("select id from cs_entity where id=? and active=true for update",i.entityId());
    var supplier = s.supplier(i, request.supplierId(), true);
    var profile = profile(i, request.commerceId());
    String hash = s.hash(request);
    var old =
        s.db.queryForList(
            "select * from cs_commercial_order where entity_id=? and create_key=?",
            i.entityId(),
            request.requestKey());
    if (!old.isEmpty()) {
      require(
          old.getFirst().get("create_hash").equals(hash),
          "Clave de creación usada con otro contenido");
      owner(i, old.getFirst());
      require(s.orderPolicy().equals(revision(old.getFirst()).get("policy_id")),"Clave pertenece a otra naturaleza");
      return read((String) old.getFirst().get("id"));
    }
    String id = id();
    s.db.update(
        "insert into cs_commercial_order values(?,?,?,?,?,?,?,?,?,?)",
        id,
        i.entityId(),
        request.commerceId(),
        request.supplierId(),
        1L,
        "BORRADOR",
        i.accountId(),
        now(),
        request.requestKey(),
        hash);
    saveRevision(i, id, 1, request, supplier, profile);
    event(i, id, 1, "NUEVO", "BORRADOR", "CREAR", s.fixtureFlow() ? "SIM-PEDIDO" : "PEDIDO-REAL");
    return read(id);
  }

  public Map<String, Object> revise(String id, Revise r) {
    var i = s.access.current();
    var order = order(i, id, true);
    owner(i, order);
    expected(order, r.expectedRevision());
    require(
        !order.get("status").equals("SOLICITADO"),
        "Solicitud ya vinculada: modificación corresponde a evaluación/contrato");
    require(
        order.get("commerce_id").equals(r.order().commerceId())
            && order.get("supplier_id").equals(r.order().supplierId()),
        "Para cambiar comercio o proveedor cree otro pedido");
    var supplier = s.supplier(i, r.order().supplierId(), true);
    var profile = profile(i, r.order().commerceId());
    long next = r.expectedRevision() + 1;
    // Release this order's own hold before checking the replacement revision.
    // Supplier lock serializes competing confirmations; rollback restores the old hold on failure.
    s.db.update(
        "update cs_stock_hold set status='LIBERADA' where order_id=? and status='ACTIVA'", id);
    saveRevision(i, id, next, r.order(), supplier, profile);
    s.db.update(
        "update cs_commercial_order set current_revision=?,status='BORRADOR' where id=?", next, id);
    event(i, id, next, (String) order.get("status"), "BORRADOR", "REVISAR", s.fixtureFlow() ? "SIM-CAMBIO-MATERIAL" : "CAMBIO-MATERIAL");
    return read(id);
  }

  public Map<String, Object> submit(String id, Command command) {
    var i = s.access.current();
    var order = order(i, id, true);
    owner(i, order);
    expected(order, command.expectedRevision());
    if (order.get("status").equals("ENVIADO")) return read(id);
    require(order.get("status").equals("BORRADOR"), "Solo se envía un borrador");
    currentTerms(i, order, revision(order), true);
    s.db.update("update cs_commercial_order set status='ENVIADO' where id=?", id);
    event(i, id, command.expectedRevision(), "BORRADOR", "ENVIADO", "ENVIAR", s.fixtureFlow() ? "SIM-ENVIO" : "ENVIO-PROVEEDOR");
    return read(id);
  }

  public Map<String, Object> confirm(String id, Command command) {
    var i = s.access.current();
    var order = order(i, id, true);
    s.manageSupplier(i, (String) order.get("supplier_id"));
    if (!s.fixtureFlow()) {
      s.access.role(i,"COMERCIO");
      require(s.operator(i,(String)order.get("supplier_id")),"Solo operador asignado confirma pedido real");
      require(!i.accountId().equals(s.commerce(i,(String)order.get("commerce_id"),false).get("owner_account")),"El comprador no puede confirmar su propio pedido como proveedor");
    }
    expected(order, command.expectedRevision());
    if (order.get("status").equals("CONFIRMADO")) {
      if (!s.fixtureFlow()) {
        var existing = revision(order);
        currentTerms(i, order, existing, true);
        require(existing.get("hold_until") != null && number(existing,"hold_until") > now(),
            "La reserva venció; revise el pedido");
      }
      return read(id);
    }
    require(order.get("status").equals("ENVIADO"), "Confirme un pedido enviado");
    var revision = revision(order);
    currentTerms(i, order, revision, true);
    var lines =
        s.db.queryForList(
            "select * from cs_order_line where order_id=? and revision=? order by product_id",
            id,
            command.expectedRevision());
    long until = now() + 24 * 60 * 60_000;
    var supplier = s.supplier(i, (String) order.get("supplier_id"), true);
    until =
        Math.min(
            until,
            ((java.sql.Date) supplier.get("agreement_until"))
                .toLocalDate()
                .plusDays(1)
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli());
    for (var line : lines) {
      var product =
          s.one("select * from cs_catalog_item where id=? for update", line.get("product_id"));
      BigDecimal held =
          s.db.queryForObject(
              "select coalesce(sum(quantity_base),0) from cs_stock_hold where product_id=? and"
                  + " (status='FINANCIADA' or (status='ACTIVA' and expires_at>?))",
              BigDecimal.class,
              line.get("product_id"),
              now());
      require(
          decimal(product, "stock_base").subtract(held).compareTo(decimal(line, "base_quantity"))
              >= 0,
          "Stock insuficiente para reservar");
      until = Math.min(until, number(product, "valid_until"));
    }
    require(until > now(), "La reserva ya venció");
    for (var line : lines)
      s.db.update(
          "insert into cs_stock_hold values(?,?,?,?,?,?)",
          id,
          command.expectedRevision(),
          line.get("product_id"),
          line.get("base_quantity"),
          until,
          "ACTIVA");
    s.db.update(
        "update cs_order_revision set confirmed_at=?,hold_until=? where order_id=? and revision=?",
        now(),
        until,
        id,
        command.expectedRevision());
    s.db.update("update cs_commercial_order set status='CONFIRMADO' where id=?", id);
    event(i, id, command.expectedRevision(), "ENVIADO", "CONFIRMADO", "CONFIRMAR", s.fixtureFlow() ? "SIM-RESERVA" : "RESERVA-STOCK");
    return read(id);
  }

  public Map<String, Object> reject(String id, Command r) {
    var i = s.access.current();
    var o = order(i, id, true);
    s.manageSupplier(i, (String) o.get("supplier_id"));
    if (!s.fixtureFlow()) {
      s.access.role(i,"COMERCIO");
      require(s.operator(i,(String)o.get("supplier_id")),"Solo operador asignado rechaza pedido real");
      require(!i.accountId().equals(s.commerce(i,(String)o.get("commerce_id"),false).get("owner_account")),"El comprador no puede rechazar como proveedor");
    }
    expected(o, r.expectedRevision());
    require(o.get("status").equals("ENVIADO"), "Solo se rechaza un pedido enviado");
    s.commercialReference(r.reason(),100);
    s.db.update("update cs_commercial_order set status='RECHAZADO' where id=?", id);
    event(i, id, r.expectedRevision(), "ENVIADO", "RECHAZADO", "RECHAZAR", r.reason());
    return read(id);
  }

  public Map<String, Object> receipt(String id, Receipt r) {
    s.requireFixtureFlow();
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN");
    s.access.strong(i);
    var o = order(i, id, true);
    expected(o, r.expectedRevision());
    require(o.get("status").equals("CONFIRMADO"), "Confirme primero el pedido");
    var rev = revision(o);
    safeRef(r.reference());
    currentTerms(i, o, rev, false);
    if (rev.get("receipt_id") != null) {
      var old = s.one("select reference from cs_order_receipt where id=?", rev.get("receipt_id"));
      require(old.get("reference").equals(r.reference()), "Aporte ya vinculado a otra referencia");
      return read(id);
    }
    require(
        s.db.queryForObject(
                "select count(*) from cs_order_receipt where order_id=?", Integer.class, id)
            == 0,
        "Existe aporte anterior: vuelva a vincular el recibo");
    BigDecimal amount = decimal(rev, "declared_contribution");
    require(amount.signum() > 0, "No hay aporte declarado");
    String receipt = id();
    s.db.update(
        "insert into cs_order_receipt values(?,?,?,?,?,?,?)",
        receipt,
        id,
        i.entityId(),
        amount,
        r.reference(),
        i.accountId(),
        now());
    s.db.update(
        "update cs_order_revision set receipt_id=? where order_id=? and revision=?",
        receipt,
        id,
        r.expectedRevision());
    s.audit.append(i.entityId(), i.accountId(), "CONTRIBUTION_CONFIRMED_SIM", id);
    return read(id);
  }

  public Map<String, Object> applyReceipt(String id, ApplyReceipt r) {
    s.requireFixtureFlow();
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN");
    s.access.strong(i);
    var o = order(i, id, true);
    expected(o, r.expectedRevision());
    require(o.get("status").equals("CONFIRMADO"), "Confirme primero la nueva revisión");
    var rev = revision(o);
    currentTerms(i, o, rev, false);
    var receipt =
        s.one(
            "select * from cs_order_receipt where id=? and order_id=? and entity_id=?",
            r.receiptId(),
            id,
            i.entityId());
    require(
        decimal(receipt, "amount").compareTo(decimal(rev, "declared_contribution")) == 0,
        "Recibo incompatible con el aporte: requiere liquidación");
    s.db.update(
        "update cs_order_revision set receipt_id=? where order_id=? and revision=?",
        r.receiptId(),
        id,
        r.expectedRevision());
    s.audit.append(i.entityId(), i.accountId(), "CONTRIBUTION_RELINKED", id);
    return read(id);
  }

  private OrderMath.Funding funding(Map<String, Object> rev) {
    BigDecimal confirmed = BigDecimal.ZERO;
    if (rev.get("receipt_id") != null)
      confirmed =
          s.db.queryForObject(
              "select amount from cs_order_receipt where id=?",
              BigDecimal.class,
              rev.get("receipt_id"));
    return OrderMath.funding(decimal(rev, "total"), decimal(rev, "eligible_total"), confirmed);
  }

  public Map<String, Object> intent(String id, Intent r) {
    s.requireFixtureFlow();
    var i = s.access.current();
    var o = order(i, id, true);
    owner(i, o);
    expected(o, r.expectedRevision());
    String hash = s.hash(List.of(id, r.expectedRevision(), POLICY));
    var byKey =
        s.db.queryForList(
            "select * from cs_financing_intent where entity_id=? and request_key=?",
            i.entityId(),
            r.requestKey());
    if (!byKey.isEmpty()) {
      require(
          byKey.getFirst().get("request_hash").equals(hash),
          "Clave de solicitud usada con otro contenido");
      return s.lower(byKey.getFirst());
    }
    var existing =
        s.db.queryForList(
            "select * from cs_financing_intent where order_id=? and revision=?",
            id,
            r.expectedRevision());
    if (!existing.isEmpty()) return s.lower(existing.getFirst());
    require(o.get("status").equals("CONFIRMADO"), "El proveedor debe confirmar el pedido");
    var rev = revision(o);
    currentTerms(i, o, rev, false);
    require(
        rev.get("hold_until") != null && number(rev, "hold_until") > now(),
        "La reserva venció; revise el pedido");
    var f = funding(rev);
    require(
        decimal(rev, "declared_contribution").signum() == 0 || rev.get("receipt_id") != null,
        "Aporte declarado sin confirmar");
    require(f.uncoveredNonEligible().signum() == 0, "Aporte debe cubrir la parte no elegible");
    require(f.financeable().signum() > 0, "No existe importe pendiente financiable");
    String intent = id();
    s.db.update(
        "insert into cs_financing_intent values(?,?,?,?,?,?,?,?,?,?)",
        intent,
        i.entityId(),
        id,
        r.expectedRevision(),
        f.financeable(),
        POLICY,
        r.requestKey(),
        hash,
        "PENDIENTE_EVALUACION",
        now());
    s.db.update("update cs_commercial_order set status='SOLICITADO' where id=?", id);
    event(
        i, id, r.expectedRevision(), "CONFIRMADO", "SOLICITADO", "SOLICITAR", "SIM-SIN-DESEMBOLSO");
    return s.lower(s.one("select * from cs_financing_intent where id=?", intent));
  }

  public List<Map<String, Object>> list() {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "COMERCIO");
    String sql =
        "select"
            + " o.id,o.commerce_id,o.supplier_id,o.current_revision,o.status,o.created_at,r.total,r.eligible_total,p.display_name"
            + " as commerce_name,s.display_name as supplier_name from cs_commercial_order o join"
            + " cs_order_revision r on r.order_id=o.id and r.revision=o.current_revision join"
            + " cs_commerce c on c.id=o.commerce_id left join cs_commerce_profile p on"
            + " p.commerce_id=c.id join cs_supplier s on s.id=o.supplier_id where o.entity_id=?"
            + (!s.fixtureFlow() && !admin(i) ? " and r.policy_id='CS-COM-REAL-1'" : "");
    if (admin(i)) return s.lower(s.db.queryForList(sql + " order by o.created_at desc", i.entityId()));
    if (!s.fixtureFlow()) s.realActor(i);
    // Match detail authorization and avoid leaking orders via stale operator assignments.
    var authorized = s.operatorSuppliers(i);
    var params = new ArrayList<Object>();
    params.add(i.entityId()); params.add(i.accountId());
    String operatorClause = "";
    if (!authorized.isEmpty()) {
      operatorClause = " or o.supplier_id in (" + String.join(",", Collections.nCopies(authorized.size(), "?")) + ")";
      params.addAll(authorized);
    }
    return s.lower(s.db.queryForList(sql + " and (c.owner_account=?" + operatorClause
        + ") order by o.created_at desc", params.toArray()));
  }

  public Map<String, Object> read(String id) {
    var i = s.access.current();
    var o = order(i, id, false);
    var rev = revision(o);
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("order", s.lower(o));
    var revision = s.lower(rev);
    revision.remove("snapshot_json");
    result.put("revision", revision);
    result.put("snapshot", s.json.readTree((String) rev.get("snapshot_json")));
    result.put("funding", funding(rev));
    result.put(
        "contributionStatus",
        rev.get("receipt_id") != null
            ? "CONFIRMADO"
            : decimal(rev, "declared_contribution").signum() > 0 ? "DECLARADO" : "SIN_APORTE");
    result.put(
        "receipts",
        s.lower(
            s.db.queryForList(
                "select id,amount,reference,confirmed_at from cs_order_receipt where order_id=?",
                id)));
    result.put(
        "revisions",
        s.lower(
            s.db.queryForList(
                "select revision,total,eligible_total,created_at from cs_order_revision where"
                    + " order_id=? order by revision",
                id)));
    result.put(
        "events",
        s.lower(
            s.db.queryForList(
                "select revision,from_status,to_status,command_name,reason,occurred_at from"
                    + " cs_order_event where order_id=? order by occurred_at",
                id)));
    result.put(
        "intents",
        s.lower(
            s.db.queryForList(
                "select id,revision,amount,status from cs_financing_intent where order_id=?", id)));
    return result;
  }

  public Map<String, Object> readRevision(String id, long number) {
    var i = s.access.current();
    order(i, id, false);
    var rev = s.one("select * from cs_order_revision where order_id=? and revision=?", id, number);
    var out = s.lower(rev);
    out.remove("snapshot_json");
    out.put("snapshot", s.json.readTree((String) rev.get("snapshot_json")));
    return out;
  }

  private void event(
      Identity i, String order, long rev, String from, String to, String command, String reason) {
    s.db.update(
        "insert into cs_order_event values(?,?,?,?,?,?,?,?,?,?)",
        id(),
        order,
        i.entityId(),
        rev,
        from,
        to,
        command,
        reason,
        i.accountId(),
        now());
    s.audit.append(i.entityId(), i.accountId(), "ORDER_" + command, order);
  }
}
