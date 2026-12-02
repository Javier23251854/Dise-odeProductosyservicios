package pe.edu.utp.microcreditos.credistock.commercial;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialReferenceLinkRequests.*;
import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.*;
import tools.jackson.databind.JsonNode;

/** Staging associations only. No reference publication may create an authorized offer or order. */
@Service
@Transactional
public class CommercialReferenceLinks {
  private final CommercialSupport s;
  private final CommercialReferenceCatalog reference;
  private final CommercialDirectory directory;

  public CommercialReferenceLinks(CommercialSupport s, CommercialReferenceCatalog reference,
      CommercialDirectory directory) {
    this.s=s; this.reference=reference; this.directory=directory;
  }

  private Identity admin() {
    var i=s.access.current();
    s.access.role(i,"ENTIDAD_ADMIN");
    if(s.fixtureFlow()) throw SecurityFault.missing();
    s.access.strong(i);
    s.realActor(i);
    return i;
  }

  private JsonNode snapshot() {
    var root=reference.snapshot();
    require(root!=null,"Importe primero el catálogo R08 íntegro");
    return root;
  }

  static JsonNode company(JsonNode root,String companyId) {
    for(var c:root.path("companies"))
      if(companyId.equals(c.path("id").asString())) return c;
    throw SecurityFault.missing();
  }

  static void checkKnownRuc(JsonNode root,String companyId,String ruc) {
    CommercialRuntimePolicy.ruc(ruc);
    for(var legal:root.path("original").path("legal_identities"))
      if(companyId.equals(legal.path("company_id").asString()))
        require(ruc.equals(legal.path("ruc").asString()),
            "RUC no coincide con la referencia documental R08; concilie antes de vincular");
  }

  record Listing(String listingId,String variantId,String packagingId,String name,
      String presentation,BigDecimal factor) {}

  static Listing listing(JsonNode root,String companyId,String listingId) {
    for(var p:root.path("products")) for(var l:p.path("listings")) {
      if(!listingId.equals(l.path("id").asString())) continue;
      if(!companyId.equals(l.path("company_id").asString())) throw SecurityFault.missing();
      String presentation=l.path("presentation").asString();
      require(Set.of("UNIDAD","CAJA","BOLSA","PAQUETE").contains(presentation),
          "Presentación aún no soportada");
      BigDecimal factor;
      try { factor=new BigDecimal(l.path("factor").asString()); }
      catch(RuntimeException ex) { throw new SecurityFault(409,"Factor inválido en R08"); }
      require(factor.signum()>0 && factor.stripTrailingZeros().scale()<=0
          && factor.compareTo(new BigDecimal("999999"))<=0
          && (!"UNIDAD".equals(presentation)||factor.compareTo(BigDecimal.ONE)==0),
          "Factor incompatible con unidad física");
      String variantId=p.path("id").asString();
      boolean physical=false;
      for(var v:root.path("original").path("catalog").path("variants"))
        if(variantId.equals(v.path("id").asString()) && "NIU".equals(v.path("base_unit").asString())) {
          physical=true; break;
        }
      require(physical,"Unidad base no conciliada");
      return new Listing(listingId,variantId,l.path("packaging_id").asString(),
          p.path("display_name").asString(),presentation,factor);
    }
    throw SecurityFault.missing();
  }

  private Map<String,Object> draftSupplier(Identity i,String supplierId,long version) {
    var supplier=s.supplier(i,supplierId,false);
    s.requireRealSupplier(supplier);
    require("BORRADOR".equals(supplier.get("status")) && supplier.get("validated_version")==null
        && supplier.get("current_account_id")==null,
        "Solo proveedores reales en borrador sin habilitación ni cuenta vinculada");
    version(supplier,version);
    return supplier;
  }

  public Map<String,Object> linkSupplier(SupplierLink r) {
    var i=admin();
    CommercialRuntimePolicy.realReference(r.identityRef(),100);
    var root=snapshot();
    company(root,r.companyId());
    var supplier=draftSupplier(i,r.supplierId(),r.expectedVersion());
    checkKnownRuc(root,r.companyId(),(String)supplier.get("tax_reference"));
    var existing=s.db.queryForList(
        "select * from cs_supplier_reference_link where entity_id=? and supplier_id=?",
        i.entityId(),r.supplierId());
    if(!existing.isEmpty()) {
      var old=existing.getFirst();
      require(r.companyId().equals(old.get("company_id")) &&
          r.identityRef().equals(old.get("identity_ref")) &&
          number(old,"supplier_version")==r.expectedVersion(),
          "Vínculo existente o versión cambiada; requiere conciliación explícita");
      return response("supplier_id",r.supplierId());
    }
    require(s.db.queryForObject(
        "select count(*) from cs_supplier_reference_link where entity_id=? and revision=? and company_id=?",
        Integer.class,i.entityId(),CommercialReferenceCatalog.REVISION,r.companyId())==0,
        "Empresa ya vinculada en esta entidad");
    s.db.update("insert into cs_supplier_reference_link (entity_id,supplier_id,revision,company_id,identity_ref,supplier_version,actor_id,created_at) values(?,?,?,?,?,?,?,?)",
        i.entityId(),r.supplierId(),CommercialReferenceCatalog.REVISION,r.companyId(),r.identityRef(),
        r.expectedVersion(),i.accountId(),now());
    s.audit.append(i.entityId(),i.accountId(),"REFERENCE_SUPPLIER_LINKED",r.supplierId());
    return response("supplier_id",r.supplierId());
  }

  public Map<String,Object> linkItem(ItemLink r) {
    var i=admin();
    CommercialRuntimePolicy.realReference(r.sku(),40);
    CommercialRuntimePolicy.realReference(r.priceEvidenceRef(),100);
    CommercialRuntimePolicy.realReference(r.stockEvidenceRef(),100);
    var root=snapshot();
    var supplier=s.supplier(i,r.supplierId(),false);
    s.requireRealSupplier(supplier);
    version(supplier,r.expectedSupplierVersion());
    if ("HABILITADO".equals(supplier.get("status"))) s.supplier(i,r.supplierId(),true);
    else draftSupplier(i,r.supplierId(),r.expectedSupplierVersion());
    var link=s.one("select * from cs_supplier_reference_link where entity_id=? and supplier_id=?",
        i.entityId(),r.supplierId());
    require(CommercialReferenceCatalog.REVISION.equals(link.get("revision"))
        && number(link,"supplier_version")==r.expectedSupplierVersion(),
        "Vínculo del proveedor desactualizado");
    var listing=listing(root,(String)link.get("company_id"),r.listingId());
    require(r.stockBase().signum()>=0 && r.stockBase().stripTrailingZeros().scale()<=0,
        "Inventario de unidad física debe ser entero");
    require(r.validUntil().toEpochMilli()>now(),"Precio o stock vencidos");
    require(r.priceNet().signum()>0 && r.taxRate().signum()>=0 && r.taxRate().compareTo(BigDecimal.ONE)<=0
        && r.discountRate().signum()>=0 && r.discountRate().compareTo(BigDecimal.ONE)<0,"Precio neto, impuesto o descuento inválido");
    require(s.db.queryForObject(
        "select count(*) from cs_catalog_reference_link where entity_id=? and supplier_id=? and packaging_id=?",
        Integer.class,i.entityId(),r.supplierId(),listing.packagingId())==0,
        "Presentación ya vinculada; no cree un SKU duplicado");
    require(s.db.queryForObject("select count(*) from cs_catalog_item where supplier_id=? and sku=?",
        Integer.class,r.supplierId(),r.sku())==0,"SKU ya existe en este proveedor");
    // All commercial values come from explicit request; never from the public listing.
    var request=new CommercialRequests.Catalog(r.sku(),listing.name(),"NIU",listing.presentation(),
        listing.factor(),r.priceNet(),r.taxRate(),r.discountRate(),false,r.stockBase(),r.validUntil());
    var item=directory.insertCatalogItem(i,r.supplierId(),request);
    String productId=(String)item.get("id");
    s.db.update("insert into cs_catalog_reference_link (entity_id,supplier_id,product_id,listing_id,variant_id,packaging_id,price_evidence_ref,stock_evidence_ref,catalog_version,actor_id,created_at) values(?,?,?,?,?,?,?,?,?,?,?)",
        i.entityId(),r.supplierId(),productId,listing.listingId(),listing.variantId(),listing.packagingId(),
        r.priceEvidenceRef(),r.stockEvidenceRef(),number(item,"version"),i.accountId(),now());
    s.audit.append(i.entityId(),i.accountId(),"REFERENCE_ITEM_STAGED",productId);
    return response("product_id",productId);
  }

  private static Map<String,Object> response(String key,String id) {
    return Map.of(key,id,"status","PENDIENTE_VERIFICACION","can_order",false,"financeable",false);
  }

  public Map<String,Object> links() {
    var i=admin();
    var supplierLinks=s.lower(s.db.queryForList(
        "select l.*,s.display_name,s.status,s.version as current_version from cs_supplier_reference_link l join cs_supplier s on s.id=l.supplier_id and s.entity_id=l.entity_id where l.entity_id=? order by l.company_id",
        i.entityId()));
    var itemLinks=s.lower(s.db.queryForList(
        "select l.*,c.sku,c.display_name,c.price_net,c.stock_base,c.valid_until,c.version as current_version from cs_catalog_reference_link l join cs_catalog_item c on c.id=l.product_id and c.entity_id=l.entity_id and c.supplier_id=l.supplier_id where l.entity_id=? order by l.supplier_id,l.packaging_id",
        i.entityId()));
    return Map.of("suppliers",supplierLinks,"items",itemLinks,"can_order",false,"financeable",false);
  }
}
