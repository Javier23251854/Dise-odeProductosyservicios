package pe.edu.utp.microcreditos.credistock.commercial;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialRequests.*;
import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

import java.math.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.*;

@Service
@Transactional
public class CommercialDirectory {
  private final CommercialSupport s;
  private final FieldCipher cipher;

  public CommercialDirectory(CommercialSupport s, FieldCipher cipher) {
    this.s = s;
    this.cipher = cipher;
  }

  private Identity administrator() {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN");
    s.access.strong(i);
    return i;
  }

  public Map<String, Object> context() {
    var i = s.access.current();
    String commerceName = null;
    if ("COMERCIO".equals(i.role())) {
        var list = ownCommerces(i);
        if (!list.isEmpty() && list.getFirst().get("display_name") != null)
          commerceName = (String) list.getFirst().get("display_name");
    }
    
    java.util.Map<String, Object> res = new java.util.HashMap<>();
    res.put("identity", i);
    res.put("commercialFixtures", s.fixtureFlow());
    res.put("commercialRealOrders", s.realOrderFlow());
    res.put("commercialReferenceBrowse", s.referenceBrowse() && Set.of("ENTIDAD_ADMIN","ANALISTA","COMERCIO").contains(i.role()));
    if (commerceName != null) res.put("commerceName", commerceName);
    res.put("supplierIds", s.operatorSuppliers(i));
    return res;
  }

  
  public java.util.List<java.util.Map<String, Object>> members() {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA");
    return s.lower(s.db.queryForList("select m.account_id, m.role_name, m.active, a.username from cs_membership m join cs_account a on a.id = m.account_id where m.entity_id=?", i.entityId()));
  }

  public List<Map<String, Object>> commerces() {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "COMERCIO");
    if ("COMERCIO".equals(i.role())) return ownCommerces(i);
    String sql = COMMERCE_LIST + " where c.entity_id=?"
        + (s.fixtureFlow() ? "" : " and c.synthetic=false") + " order by c.id";
    return s.lower(s.db.queryForList(sql, i.entityId()));
  }

  private static final String COMMERCE_LIST =
      "select c.id,c.owner_account,c.synthetic,p.display_name,p.activity,p.representation_status,p.version"
          + " from cs_commerce c left join cs_commerce_profile p"
          + " on p.commerce_id=c.id and p.entity_id=c.entity_id";

  private List<Map<String, Object>> ownCommerces(Identity i) {
    // Same scope as ownProfileLocked; no synthetic name leaks through /context.
    boolean fixtures = s.fixtureFlow();
    String realOwner = fixtures ? "" :
        " and exists (select 1 from cs_account a join cs_person person on person.id=a.person_id"
        + " where a.id=c.owner_account and a.active=true and person.synthetic=false)";
    return s.lower(s.db.queryForList(COMMERCE_LIST
        + " where c.entity_id=? and c.owner_account=? and c.synthetic=?"
        + realOwner + " order by c.id", i.entityId(), i.accountId(), fixtures));
  }

  // Representation version is used by order revisions. Economic declarations use
  // a separate revision ledger so changes do not invalidate representation or orders.
  private static final List<String> ECON_AMOUNTS =
      List.of("monthly_sales", "operating_expenses", "external_debt");

  private Map<String, Object> ownProfileLocked(Identity i, String id) {
    s.access.role(i, "COMERCIO");
    // Economic declarations are not order or financing authorization.
    // Match the execution mode strictly and reject synthetic identities outside fixtures.
    s.realActor(i);
    return s.lower(s.one(
        "select c.id as commerce_id,p.display_name,p.activity,p.representation_status,"
            + "p.version,p.monthly_sales,p.business_age_months,p.operating_expenses,p.external_debt"
            + " from cs_commerce c join cs_commerce_profile p"
            + " on p.commerce_id=c.id and p.entity_id=c.entity_id"
            + " where c.id=? and c.entity_id=? and c.owner_account=? and c.synthetic=? for update",
        id, i.entityId(), i.accountId(), s.fixtureFlow()));
  }

  private long economicRevision(Identity i, String id) {
    return s.db.queryForObject(
        "select coalesce(max(revision),0) from cs_commerce_economic_revision where commerce_id=? and entity_id=?",
        Long.class, id, i.entityId());
  }

  private Map<String, Object> exactAmounts(Map<String, Object> row) {
    for (String key : ECON_AMOUNTS) {
      if (row.get(key) instanceof BigDecimal amount) row.put(key, amount.toPlainString());
    }
    return row;
  }

  private Map<String, Object> ownProfileView(Identity i, String id, Map<String, Object> row) {
    row.put("economic_revision", economicRevision(i, id));
    row.put("history", s.lower(s.db.queryForList(
        "select revision,recorded_at,monthly_sales,business_age_months,operating_expenses,external_debt"
            + " from cs_commerce_economic_revision where commerce_id=? and entity_id=?"
            + " order by revision desc limit 20", id, i.entityId())).stream().map(this::exactAmounts).toList());
    return exactAmounts(row);
  }

  public Map<String, Object> ownProfile(String id) {
    var i = s.access.current();
    return ownProfileView(i, id, ownProfileLocked(i, id));
  }

  private static BigDecimal declaration(String value) {
    if (value == null || !value.matches("(?:[0-9]{1,15}(?:\\.[0-9]{1,4})?)?"))
      throw new SecurityFault(400, "Importe declarado inválido");
    return value.isEmpty() ? null : new BigDecimal(value).setScale(4);
  }

  private static Integer ageDeclaration(String value) {
    if (value == null || !value.matches("[0-9]{0,10}"))
      throw new SecurityFault(400, "Antigüedad declarada inválida");
    if (value.isEmpty()) return null;
    long n = Long.parseLong(value);
    // Same limit as onboarding; legacy declarations remain readable.
    if (n > 1200) throw new SecurityFault(400, "La antigüedad del negocio no puede superar 1200 meses");
    return (int)n;
  }

  private void economicSnapshot(Identity i, String id, long revision, BigDecimal sales,
      Integer age, BigDecimal expenses, BigDecimal debt) {
    s.db.update("insert into cs_commerce_economic_revision"
        + "(commerce_id,entity_id,revision,recorded_at,monthly_sales,business_age_months,operating_expenses,external_debt)"
        + " values(?,?,?,?,?,?,?,?)", id, i.entityId(), revision, now(), sales, age, expenses, debt);
  }

  public Map<String, Object> editOwnProfile(String id, EconomicProfileEdit r) {
    var i = s.access.current();
    var before = ownProfileLocked(i, id);
    long revision = economicRevision(i, id);
    require(r.expectedRevision() != null && r.expectedRevision() == revision,
        "Ficha desactualizada; vuelva a consultar");
    var sales = declaration(r.monthlySales());
    var age = ageDeclaration(r.businessAgeMonths());
    var expenses = declaration(r.operatingExpenses());
    var debt = declaration(r.externalDebt());
    // DECIMAL(19,4) returns the same scale; the first snapshot preserves the
    // original declaration at the time of its first edit (not its original date).
    if (Objects.equals(sales, before.get("monthly_sales"))
        && Objects.equals(age, before.get("business_age_months"))
        && Objects.equals(expenses, before.get("operating_expenses"))
        && Objects.equals(debt, before.get("external_debt")))
      return ownProfileView(i, id, before);
    if (revision == 0)
      economicSnapshot(i, id, 0, (BigDecimal)before.get("monthly_sales"),
          (Integer)before.get("business_age_months"), (BigDecimal)before.get("operating_expenses"),
          (BigDecimal)before.get("external_debt"));
    require(s.db.update("update cs_commerce_profile set monthly_sales=?,business_age_months=?,"
        + "operating_expenses=?,external_debt=? where commerce_id=? and entity_id=?",
        sales, age, expenses, debt, id, i.entityId()) == 1, "Ficha no actualizada");
    economicSnapshot(i, id, revision + 1, sales, age, expenses, debt);
    s.audit.append(i.entityId(), i.accountId(), "COMMERCE_ECONOMIC_CHANGED", id);
    return ownProfileView(i, id, ownProfileLocked(i, id));
  }

  public Map<String, Object> createCommerce(Commerce r) {
    var i = s.access.current();
    s.realActor(i);
    s.access.role(i, "ENTIDAD_ADMIN", "COMERCIO");
    if ("ENTIDAD_ADMIN".equals(i.role()) && !s.fixtureFlow()) s.access.strong(i);
    if (!i.role().equals("ENTIDAD_ADMIN") && !i.accountId().equals(r.ownerAccountId()))
      throw SecurityFault.denied();
    var member =
        s.one(
            "select a.person_id from cs_membership m join cs_account a on a.id=m.account_id where"
                + " m.account_id=? and m.entity_id=? and m.active=true and a.active=true and"
                + " m.role_name='COMERCIO'",
            r.ownerAccountId(),
            i.entityId());
    if(!s.fixtureFlow()) require(s.db.queryForObject("select count(*) from cs_person where id=? and synthetic=false",Integer.class,member.get("person_id"))==1,"Titular real requerido");
    s.commercialName(r.name());
    s.commercialReference(r.representationRef(), 100);
    String id = id();
    s.db.update("insert into cs_commerce (id, entity_id, owner_account, synthetic) values(?,?,?,?)", id, i.entityId(), r.ownerAccountId(), s.fixtureFlow());
    s.db.update(
        "insert into cs_commerce_profile"
            + "(commerce_id,entity_id,display_name,activity,representation_ref,representation_status,version)"
            + " values(?,?,?,?,?,?,?)",
        id,
        i.entityId(),
        r.name(),
        r.activity(),
        r.representationRef(),
        "PENDIENTE",
        0L);
    s.audit.append(i.entityId(), i.accountId(), "COMMERCE_CREATED", id);
    return Map.of(
        "id", id, "personId", member.get("person_id"), "version", 0, "status", "PENDIENTE");
  }

  public Map<String, Object> editCommerce(String id, CommerceEdit r) {
    var i = s.access.current();
    s.realActor(i);
    s.access.role(i, "ENTIDAD_ADMIN", "COMERCIO");
    var existing = s.commerce(i, id, true);
    if ("ENTIDAD_ADMIN".equals(i.role()) && !s.fixtureFlow()) s.access.strong(i);
    require(Boolean.valueOf(s.fixtureFlow()).equals(existing.get("synthetic")),
        "Comercio no disponible en este modo de ejecución");
    s.commercialName(r.name());
    s.commercialReference(r.representationRef(), 100);
    var rows =
        s.db.queryForList("select * from cs_commerce_profile where commerce_id=? and entity_id=? for update", id, i.entityId());
    if (rows.isEmpty()) {
      require(r.expectedVersion() == 0, "Versión inválida");
      s.db.update(
          "insert into cs_commerce_profile"
              + "(commerce_id,entity_id,display_name,activity,representation_ref,representation_status,version)"
              + " values(?,?,?,?,?,?,?)",
          id,
          i.entityId(),
          r.name(),
          r.activity(),
          r.representationRef(),
          "PENDIENTE",
          1L);
    } else {
      version(rows.getFirst(), r.expectedVersion());
      s.db.update(
          "update cs_commerce_profile set"
              + " display_name=?,activity=?,representation_ref=?,representation_status='PENDIENTE',version=version+1"
              + " where commerce_id=? and entity_id=?",
          r.name(),
          r.activity(),
          r.representationRef(),
          id, i.entityId());
    }
    s.audit.append(i.entityId(), i.accountId(), "COMMERCE_CHANGED", id);
    return s.lower(s.commerce(i, id, true));
  }

  public Map<String, Object> validateCommerce(String id, Version r) {
    s.requireFixtureFlow();
    var i = administrator();
    s.commerce(i, id, false);
    var p = s.one("select * from cs_commerce_profile where commerce_id=? for update", id);
    version(p, r.expectedVersion());
    safeRef((String) p.get("representation_ref"));
    s.db.update(
        "update cs_commerce_profile set representation_status='VALIDADO_SIMULACION' where"
            + " commerce_id=?",
        id);
    s.audit.append(i.entityId(), i.accountId(), "REPRESENTATION_VALIDATED", id);
    return s.lower(s.commerce(i, id, false));
  }

  public List<Map<String, Object>> suppliers() {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "COMERCIO");
    return s.lower(
        s.db.queryForList(
            "select"
                + " id,display_name,tax_reference,status,version,validated_version,agreement_from,agreement_until,current_account_id"
                + " from cs_supplier where entity_id=?"
                + (s.fixtureFlow() ? "" : " and upper(display_name) not like 'SIM-%'"
                    + " and upper(tax_reference) not like 'SIM-%'"
                    + " and upper(agreement_ref) not like 'SIM-%'"
                    + " and upper(refund_ref) not like 'SIM-%'")
                + " order by display_name",
            i.entityId()));
  }

  private void supplierFields(Supplier r) {
    s.commercialName(r.name());
    s.commercialRuc(r.taxReference());
    s.commercialReference(r.agreementRef(), 100);
    s.commercialReference(r.refundRef(), 100);
    require(!r.agreementUntil().isBefore(r.agreementFrom()), "Vigencia de convenio inválida");
  }

  public Map<String, Object> createSupplier(Supplier r) {
    var i = administrator();
    s.realActor(i);
    supplierFields(r);
    String id = id();
    s.db.update(
        "insert into"
            + " cs_supplier(id,entity_id,display_name,tax_reference,agreement_ref,agreement_from,agreement_until,refund_ref,status,version)"
            + " values(?,?,?,?,?,?,?,?,?,0)",
        id,
        i.entityId(),
        r.name(),
        r.taxReference(),
        r.agreementRef(),
        r.agreementFrom(),
        r.agreementUntil(),
        r.refundRef(),
        "BORRADOR");
    s.audit.append(i.entityId(), i.accountId(), "SUPPLIER_CREATED", id);
    return s.lower(s.supplier(i, id, false));
  }

  public Map<String, Object> editSupplier(String id, SupplierEdit request) {
    var i = administrator();
    s.realActor(i);
    var existing = s.supplier(i, id, false);
    s.requireRealSupplier(existing);
    version(existing, request.expectedVersion());
    var r = request.supplier();
    supplierFields(r);
    if (!s.fixtureFlow() && !Objects.equals(existing.get("tax_reference"), r.taxReference()))
      require(s.db.queryForObject("select count(*) from cs_supplier_reference_link where entity_id=? and supplier_id=?", Integer.class,i.entityId(),id)==0,
          "No cambie el RUC de un proveedor vinculado; requiere conciliación de identidad");
    s.db.update(
        "update cs_supplier set"
            + " display_name=?,tax_reference=?,agreement_ref=?,agreement_from=?,agreement_until=?,refund_ref=?,version=version+1,status='BORRADOR',validated_version=null,validation_refs=null"
            + " where id=?",
        r.name(),
        r.taxReference(),
        r.agreementRef(),
        r.agreementFrom(),
        r.agreementUntil(),
        r.refundRef(),
        id);
    if (!s.fixtureFlow()) {
      s.db.update("update cs_supplier_reference_link set reviewed_by=null,reviewed_at=null,account_declared_by=null where entity_id=? and supplier_id=?",i.entityId(),id);
      s.db.update("update cs_catalog_reference_link set reviewed_by=null,reviewed_at=null where entity_id=? and supplier_id=?",i.entityId(),id);
      s.revokeSupplierOperators(i,id);
    }
    s.audit.append(i.entityId(), i.accountId(), "SUPPLIER_TERMS_CHANGED", id);
    return s.lower(s.supplier(i, id, false));
  }

  public Map<String, Object> bank(String id, Bank r) {
    s.requireFixtureFlow();
    var i = administrator();
    version(s.supplier(i, id, false), r.expectedVersion());
    safeRef(r.holderReference());
    String account = id();
    s.db.update(
        "insert into cs_supplier_account values(?,?,?,?,?,?,?)",
        account,
        id,
        i.entityId(),
        r.holderReference(),
        cipher.encrypt(i.entityId(), account, "supplier_account", r.accountNumber()),
        r.currency(),
        now());
    s.db.update(
        "update cs_supplier set"
            + " current_account_id=?,version=version+1,status='BORRADOR',validated_version=null,validation_refs=null"
            + " where id=?",
        account,
        id);
    s.audit.append(i.entityId(), i.accountId(), "SUPPLIER_ACCOUNT_CHANGED", id);
    return s.lower(s.supplier(i, id, false));
  }

  public Map<String, Object> validateSupplier(String id, ValidateSupplier r) {
    s.requireFixtureFlow();
    var i = administrator();
    var row = s.supplier(i, id, false);
    version(row, r.expectedVersion());
    var account =
        s.one(
            "select holder_reference from cs_supplier_account where id=? and supplier_id=? and"
                + " entity_id=?",
            row.get("current_account_id"),
            id,
            i.entityId());
    require(
        account.get("holder_reference").equals(row.get("tax_reference")),
        "El titular no coincide con el proveedor");
    require(
        !today().isBefore(((java.sql.Date) row.get("agreement_from")).toLocalDate())
            && !today().isAfter(((java.sql.Date) row.get("agreement_until")).toLocalDate()),
        "Convenio fuera de vigencia");
    String refs =
        String.join(
            ",",
            List.of(
                safeRef(r.taxEvidence()),
                safeRef(r.authorityEvidence()),
                safeRef(r.accountEvidence()),
                safeRef(r.refundEvidence())));
    s.db.update(
        "update cs_supplier set status='HABILITADO',validated_version=version,validation_refs=?"
            + " where id=?",
        refs,
        id);
    s.audit.append(i.entityId(), i.accountId(), "SUPPLIER_ENABLED_SIMULATION", id);
    return s.lower(s.supplier(i, id, false));
  }

  public Map<String, Object> suspend(String id, Version r) {
    var i = administrator();
    s.realActor(i);
    s.requireRealSupplier(s.supplier(i,id,false));
    version(s.supplier(i, id, false), r.expectedVersion());
    s.db.update(
        "update cs_supplier set status='SUSPENDIDO',version=version+1,validated_version=null where"
            + " id=?",
        id);
    if (!s.fixtureFlow()) {
      s.db.update("update cs_supplier_reference_link set reviewed_by=null,reviewed_at=null where entity_id=? and supplier_id=?",i.entityId(),id);
      s.db.update("update cs_catalog_reference_link set reviewed_by=null,reviewed_at=null where entity_id=? and supplier_id=?",i.entityId(),id);
    }
    if (!s.fixtureFlow()) s.revokeSupplierOperators(i,id);
    s.audit.append(i.entityId(), i.accountId(), "SUPPLIER_SUSPENDED", id);
    return s.lower(s.supplier(i, id, false));
  }

  public void assign(String id, Assign r) {
    s.requireFixtureFlow();
    var i = administrator();
    s.supplier(i, id, false);
    s.one(
        "select m.account_id from cs_membership m join cs_account a on a.id=m.account_id where"
            + " m.account_id=? and m.entity_id=? and m.active=true and a.active=true and"
            + " m.role_name='COMERCIO'",
        r.accountId(),
        i.entityId());
    if (s.db.update(
            "update cs_supplier_operator set active=true where supplier_id=? and account_id=?",
            id,
            r.accountId())
        == 0)
      s.db.update(
          "insert into cs_supplier_operator values(?,?,?,true)", id, i.entityId(), r.accountId());
    s.audit.append(i.entityId(), i.accountId(), "SUPPLIER_OPERATOR_ASSIGNED", id);
  }

  public void unassign(String id, String account) {
    s.requireFixtureFlow();
    var i = administrator();
    s.supplier(i, id, false);
    s.db.update(
        "update cs_supplier_operator set active=false where supplier_id=? and account_id=? and"
            + " entity_id=?",
        id,
        account,
        i.entityId());
    s.audit.append(i.entityId(), i.accountId(), "SUPPLIER_OPERATOR_REVOKED", id);
  }

  private void validateCatalog(Catalog r) {
    s.commercialName(r.name());
    require(r.validUntil().toEpochMilli() > now(), "Precio y stock vencidos");
    require(
        !r.presentation().equals("UNIDAD") || r.unitsPerPack().compareTo(BigDecimal.ONE) == 0,
        "UNIDAD requiere factor 1");
    require(
        !r.baseUnit().equals("NIU") || r.unitsPerPack().stripTrailingZeros().scale() <= 0,
        "Unidades físicas requieren factor entero");
    require(
        !r.baseUnit().equals("NIU") || r.stockBase().stripTrailingZeros().scale() <= 0,
        "Inventario de unidad física debe ser entero");
  }

  public List<Map<String, Object>> catalog(String id) {
    var i = s.access.current();
    s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA", "COMERCIO");
    s.requireRealSupplier(s.supplier(i, id, false));
    if (!s.fixtureFlow()) {
      if (!s.realOrderFlow()) return List.of();
      var supplier=s.supplier(i,id,true);
      return s.lower(s.db.queryForList("select c.*,c.stock_base-coalesce((select sum(h.quantity_base) from cs_stock_hold h where h.product_id=c.id and (h.status='FINANCIADA' or (h.status='ACTIVA' and h.expires_at>?))),0) as available_base from cs_catalog_item c join cs_catalog_reference_link l on l.entity_id=c.entity_id and l.supplier_id=c.supplier_id and l.product_id=c.id where c.supplier_id=? and c.entity_id=? and l.catalog_version=c.version and l.reviewed_by is not null and l.reviewed_at is not null and c.valid_until>? and c.eligible=false and c.price_net>0 and c.discount_rate>=0 and c.discount_rate<1 and c.tax_rate>=0 and c.tax_rate<=1 and c.base_unit='NIU' and c.units_per_pack>0 and c.units_per_pack= floor(c.units_per_pack) and c.presentation in ('UNIDAD','CAJA','BOLSA','PAQUETE') and (c.presentation<>'UNIDAD' or c.units_per_pack=1) order by c.sku",now(),id,i.entityId(),now()));
    }
    return s.lower(
        s.db.queryForList(
            "select c.*,c.stock_base-coalesce((select sum(h.quantity_base) from cs_stock_hold h"
                + " where h.product_id=c.id and (h.status='FINANCIADA' or (h.status='ACTIVA' and"
                + " h.expires_at>?))),0) as available_base from cs_catalog_item c where"
                + " c.supplier_id=? and c.entity_id=? order by c.sku",
            now(),
            id,
            i.entityId()));
  }

  public Map<String, Object> createItem(String supplier, Catalog r) {
    s.requireFixtureFlow();
    var i = s.access.current();
    s.supplier(i, supplier, false);
    s.manageSupplier(i, supplier);
    return insertCatalogItem(i, supplier, r);
  }

  // Shared insertion; callers must enforce tenant, supplier lock, authorization and real/fixture policy.
  Map<String, Object> insertCatalogItem(Identity i, String supplier, Catalog r) {
    validateCatalog(r);
    String id = id();
    s.db.update(
        "insert into cs_catalog_item values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
        id,
        i.entityId(),
        supplier,
        r.sku(),
        r.name(),
        r.baseUnit(),
        r.presentation(),
        r.unitsPerPack(),
        r.priceNet(),
        r.taxRate(),
        r.discountRate(),
        r.eligible(),
        r.stockBase(),
        r.validUntil().toEpochMilli(),
        0L);
    s.audit.append(i.entityId(), i.accountId(), "CATALOG_CREATED", id);
    return s.lower(s.one("select * from cs_catalog_item where id=?", id));
  }

  public Map<String, Object> updateItem(String id, CatalogEdit request) {
    s.requireFixtureFlow();
    var i = s.access.current();
    var p =
        s.one(
            "select supplier_id from cs_catalog_item where id=? and entity_id=?", id, i.entityId());
    s.supplier(i, (String) p.get("supplier_id"), false);
    s.manageSupplier(i, (String) p.get("supplier_id"));
    var row =
        s.one(
            "select * from cs_catalog_item where id=? and entity_id=? for update",
            id,
            i.entityId());
    version(row, request.expectedVersion());
    var r = request.item();
    validateCatalog(r);
    BigDecimal held =
        s.db.queryForObject(
            "select coalesce(sum(quantity_base),0) from cs_stock_hold where product_id=? and"
                + " (status='FINANCIADA' or (status='ACTIVA' and expires_at>?))",
            BigDecimal.class,
            id,
            now());
    require(r.stockBase().compareTo(held) >= 0, "Stock menor que las reservas vigentes");
    require(row.get("base_unit").equals(r.baseUnit()), "Para cambiar unidad base cree otro SKU");
    s.db.update(
        "update cs_catalog_item set"
            + " sku=?,display_name=?,presentation=?,units_per_pack=?,price_net=?,tax_rate=?,discount_rate=?,eligible=?,stock_base=?,valid_until=?,version=version+1"
            + " where id=?",
        r.sku(),
        r.name(),
        r.presentation(),
        r.unitsPerPack(),
        r.priceNet(),
        r.taxRate(),
        r.discountRate(),
        r.eligible(),
        r.stockBase(),
        r.validUntil().toEpochMilli(),
        id);
    s.audit.append(i.entityId(), i.accountId(), "CATALOG_CHANGED", id);
    return s.lower(s.one("select * from cs_catalog_item where id=?", id));
  }
}
