package pe.edu.utp.microcreditos.credistock.commercial;

import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import pe.edu.utp.microcreditos.credistock.*;
import tools.jackson.databind.json.JsonMapper;

@Component
public class CommercialSupport {
  public static final String POLICY = "CS-COM-SIM-1";
  public static final String REAL_POLICY = "CS-COM-REAL-1";
  public final JdbcTemplate db;
  public final AccessContext access;
  public final AuditTrail audit;
  public final JsonMapper json;
  @Autowired private Environment environment;

  public CommercialSupport(JdbcTemplate d, AccessContext a, AuditTrail t, JsonMapper j) {
    db = d;
    access = a;
    audit = t;
    json = j;
  }

  public static String id() {
    return UUID.randomUUID().toString();
  }

  public static long now() {
    return System.currentTimeMillis();
  }

  public static LocalDate today() {
    return LocalDate.now(ZoneOffset.UTC);
  }

  public static long number(Map<String, Object> r, String key) {
    return ((Number) r.get(key)).longValue();
  }

  public static BigDecimal decimal(Map<String, Object> r, String key) {
    return (BigDecimal) r.get(key);
  }

  public static BigDecimal money(BigDecimal n) {
    return n.setScale(2, RoundingMode.HALF_UP);
  }

  public static void require(boolean b, String message) {
    if (!b) throw new SecurityFault(409, message);
  }

  public static void synthetic(String n) {
    if (n == null || !n.startsWith("SIM-") || n.length() > 100)
      throw new SecurityFault(
          400, "Use un nombre o referencia sintética SIM- de hasta 100 caracteres");
  }

  public static String safeRef(String ref) {
    synthetic(ref);
    if (!ref.matches("[A-Za-z0-9_-]{4,100}"))
      throw new SecurityFault(400, "Referencia sintética inválida");
    return ref;
  }

  public boolean fixtureFlow() {
    return CommercialRuntimePolicy.fixtures(environment);
  }

  public boolean referenceBrowse() {
    return CommercialRuntimePolicy.referenceBrowse(environment);
  }

  public boolean realOrderFlow() {
    return CommercialRuntimePolicy.realOrders(environment);
  }

  public void requireRealOrderFlow() {
    require(realOrderFlow(), "Operación real pendiente de certificación y habilitación explícita");
  }

  public void requireOrderFlow() {
    require(fixtureFlow() || realOrderFlow(), "Pedidos pendientes de habilitación comercial");
  }

  public String orderPolicy() { return fixtureFlow() ? POLICY : REAL_POLICY; }
  public String representationStatus() { return fixtureFlow() ? "VALIDADO_SIMULACION" : "VALIDADO_REAL"; }

  public void realActor(Identity i) {
    if (!fixtureFlow())
      require(db.queryForObject("select count(*) from cs_account a join cs_person p on p.id=a.person_id where a.id=? and a.active=true and p.synthetic=false",
          Integer.class, i.accountId()) == 1, "Se requiere una identidad real");
  }

  // Shared availability rule; active unexpired holds and financed holds consume stock.
  public BigDecimal availableBase(Identity i, String product) {
    return db.queryForObject("select c.stock_base-coalesce((select sum(h.quantity_base) from cs_stock_hold h"
        + " where h.product_id=c.id and (h.status='FINANCIADA' or (h.status='ACTIVA' and h.expires_at>?))),0)"
        + " from cs_catalog_item c where c.id=? and c.entity_id=?",
        BigDecimal.class,now(),product,i.entityId());
  }

  public void requireAvailable(Identity i, String product, BigDecimal baseQuantity) {
    require(baseQuantity.signum()>0 && availableBase(i,product).compareTo(baseQuantity)>=0,
        "Cantidad supera el stock disponible; actualice el carrito");
  }

  public void requireReviewedItem(Identity i, Map<String,Object> product, String supplier) {
    if (fixtureFlow()) return;
    requireRealOrderFlow();
    require(db.queryForObject(
        "select count(*) from cs_catalog_reference_link l join cs_supplier_reference_link sl on sl.entity_id=l.entity_id and sl.supplier_id=l.supplier_id join cs_supplier sp on sp.id=sl.supplier_id and sp.entity_id=sl.entity_id where l.entity_id=? and l.supplier_id=? and l.product_id=? and l.catalog_version=? and l.reviewed_by is not null and l.reviewed_at is not null and sl.reviewed_by is not null and sl.reviewed_at is not null and sl.revision='R08' and sl.supplier_version=sp.version and sp.status='HABILITADO' and sp.validated_version=sp.version and sp.current_account_id is not null",
        Integer.class,i.entityId(),supplier,product.get("id"),number(product,"version"))==1
        && Boolean.FALSE.equals(product.get("eligible"))
        && number(product,"valid_until")>now()
        && "NIU".equals(product.get("base_unit"))
        && decimal(product,"units_per_pack").signum()>0
        && decimal(product,"units_per_pack").stripTrailingZeros().scale()<=0
        && Set.of("UNIDAD","CAJA","BOLSA","PAQUETE").contains(product.get("presentation"))
        && (!"UNIDAD".equals(product.get("presentation")) || decimal(product,"units_per_pack").compareTo(BigDecimal.ONE)==0)
        && decimal(product,"price_net").signum()>0
        && decimal(product,"tax_rate").signum()>=0 && decimal(product,"tax_rate").compareTo(BigDecimal.ONE)<=0
        && decimal(product,"discount_rate").signum()>=0 && decimal(product,"discount_rate").compareTo(BigDecimal.ONE)<0, "SKU sin revisión comercial vigente");
  }

  public void requireFixtureFlow() {
    require(fixtureFlow(), "Operación pendiente de habilitación comercial con evidencia real");
  }

  public void commercialName(String name) {
    if (fixtureFlow()) synthetic(name);
    else CommercialRuntimePolicy.realText(name, 100);
  }

  public void commercialReference(String ref, int max) {
    if (fixtureFlow()) safeRef(ref);
    else CommercialRuntimePolicy.realReference(ref, max);
  }

  public void commercialRuc(String ref) {
    if (fixtureFlow()) safeRef(ref);
    else CommercialRuntimePolicy.ruc(ref);
  }

  public void requireRealSupplier(Map<String, Object> supplier) {
    if (!fixtureFlow() && (CommercialRuntimePolicy.syntheticValue((String) supplier.get("display_name"))
        || CommercialRuntimePolicy.syntheticValue((String) supplier.get("tax_reference"))
        || CommercialRuntimePolicy.syntheticValue((String) supplier.get("agreement_ref"))
        || CommercialRuntimePolicy.syntheticValue((String) supplier.get("refund_ref"))))
      throw SecurityFault.missing();
  }

  public static void version(Map<String, Object> r, long expected) {
    require(number(r, "version") == expected, "Versión desactualizada; vuelva a consultar");
  }

  public String encode(Object value) {
    return json.writeValueAsString(value);
  }

  public String hash(Object value) {
    return CryptoSupport.hash(encode(value));
  }

  public Map<String, Object> one(String sql, Object... args) {
    var rows = db.queryForList(sql, args);
    if (rows.isEmpty()) throw SecurityFault.missing();
    return rows.getFirst();
  }

  public boolean operator(Identity i, String supplier) {
    return operatorSuppliers(i).contains(supplier);
  }

  public List<String> operatorSuppliers(Identity i) {
    if (fixtureFlow()) return db.query(
        "select supplier_id from cs_supplier_operator where account_id=? and entity_id=? and active=true",
        (r,n)->r.getString(1),i.accountId(),i.entityId());
    if (!realOrderFlow() || !"COMERCIO".equals(i.role())) return List.of();
    return db.query("select o.supplier_id from cs_supplier_operator o"
        + " join cs_supplier p on p.id=o.supplier_id and p.entity_id=o.entity_id"
        + " join cs_supplier_reference_link l on l.supplier_id=p.id and l.entity_id=p.entity_id"
        + " join cs_account a on a.id=o.account_id join cs_person person on person.id=a.person_id"
        + " join cs_membership m on m.account_id=a.id and m.entity_id=o.entity_id"
        + " where o.account_id=? and o.entity_id=? and o.active=true"
        + " and a.active=true and person.synthetic=false and m.active=true and m.role_name='COMERCIO'"
        + " and p.status='HABILITADO' and p.validated_version=p.version and p.current_account_id is not null"
        + " and l.revision=? and l.supplier_version=p.version and l.reviewed_by is not null and l.reviewed_at is not null"
        + " and p.agreement_from<=? and p.agreement_until>=?",
        (rs,n)->rs.getString(1),i.accountId(),i.entityId(),CommercialReferenceCatalog.REVISION,today(),today());
  }

  public void revokeSupplierOperators(Identity i,String supplier) {
    db.update("update cs_supplier_operator set active=false where entity_id=? and supplier_id=? and active=true",
        i.entityId(),supplier);
  }

  public void manageSupplier(Identity i, String supplier) {
    access.role(i, "ENTIDAD_ADMIN", "COMERCIO");
    if (!i.role().equals("ENTIDAD_ADMIN") && !operator(i, supplier)) throw SecurityFault.denied();
  }

  public Map<String, Object> supplier(Identity i, String supplier, boolean enabled) {
    var r =
        one(
            "select * from cs_supplier where id=? and entity_id=? for update",
            supplier,
            i.entityId());
    if (enabled) {
      if (!fixtureFlow()) {
        requireRealOrderFlow();
        requireRealSupplier(r);
        require(r.get("current_account_id") != null && db.queryForObject(
            "select count(*) from cs_supplier_reference_link where entity_id=? and supplier_id=? and supplier_version=? and reviewed_by is not null and reviewed_at is not null",
            Integer.class,i.entityId(),supplier,number(r,"version"))==1,
            "Proveedor sin revisión real vigente");
      }
      require(
          r.get("status").equals("HABILITADO")
              && r.get("validated_version") != null
              && number(r, "version") == number(r, "validated_version"),
          "Proveedor pendiente de habilitación de su versión actual");
      require(
          !today().isBefore(((java.sql.Date) r.get("agreement_from")).toLocalDate())
              && !today().isAfter(((java.sql.Date) r.get("agreement_until")).toLocalDate()),
          "Convenio fuera de vigencia");
    }
    return r;
  }

  public Map<String, Object> commerce(Identity i, String id, boolean ownerOnly) {
    var r =
        one(
            "select"
                + " c.*,p.display_name,p.activity,p.version,p.representation_status,p.representation_ref"
                + " from cs_commerce c left join cs_commerce_profile p on p.commerce_id=c.id where"
                + " c.id=? and c.entity_id=?",
            id,
            i.entityId());
    if (ownerOnly
        && !Set.of("ENTIDAD_ADMIN", "ANALISTA").contains(i.role())
        && !i.accountId().equals(r.get("owner_account"))) throw SecurityFault.missing();
    return r;
  }

  // Preserve the original synthetic-only contract for legacy financial callers.
  public void activeCommerce(Identity i, String commerce) {
    requireActiveCommerce(i, commerce, true);
  }

  public void activeOrderCommerce(Identity i, String commerce) {
    requireOrderFlow();
    requireActiveCommerce(i, commerce, fixtureFlow());
  }

  private void requireActiveCommerce(Identity i, String commerce, boolean synthetic) {
    require(
        db.queryForObject(
                "select count(*) from cs_commerce c join cs_account a on a.id=c.owner_account join"
                    + " cs_membership m on m.account_id=a.id and m.entity_id=c.entity_id where"
                    + " c.id=? and c.entity_id=? and c.synthetic=? and a.active=true and"
                    + " m.active=true and m.role_name='COMERCIO'",
                Integer.class,
                commerce,
                i.entityId(),
                synthetic)
            == 1,
        "El comercio o su titular no están habilitados");
    if (!synthetic) require(db.queryForObject("select count(*) from cs_commerce c join cs_account a on a.id=c.owner_account join cs_person p on p.id=a.person_id where c.id=? and c.entity_id=? and p.synthetic=false", Integer.class,commerce,i.entityId())==1,"Titular real requerido");
  }

  public Map<String, Object> lower(Map<String, Object> row) {
    Map<String, Object> result = new LinkedHashMap<>();
    row.forEach((k, v) -> result.put(k.toLowerCase(Locale.ROOT), v));
    return result;
  }

  public List<Map<String, Object>> lower(List<Map<String, Object>> rows) {
    return rows.stream().map(this::lower).toList();
  }
}
