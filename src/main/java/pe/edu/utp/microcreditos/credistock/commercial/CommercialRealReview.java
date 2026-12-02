package pe.edu.utp.microcreditos.credistock.commercial;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialRealReviewRequests.*;
import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.*;

@Service
@Transactional
public class CommercialRealReview {
  private final CommercialSupport s;
  private final CommercialReferenceCatalog reference;
  private final FieldCipher cipher;

  public CommercialRealReview(CommercialSupport s, CommercialReferenceCatalog reference, FieldCipher cipher) {
    this.s=s; this.reference=reference; this.cipher=cipher;
  }

  private Identity admin() {
    var i=s.access.current();
    s.access.role(i,"ENTIDAD_ADMIN");
    s.access.strong(i);
    s.requireRealOrderFlow();
    s.realActor(i);
    return i;
  }
  private static void ref(String r){CommercialRuntimePolicy.realReference(r,100);}
  private static void reviewed(boolean value){require(value,"Confirme revisión documental efectiva");}
  private Map<String,Object> supplier(Identity i,String id,long expected) {
    var p=s.supplier(i,id,false);
    s.requireRealSupplier(p); version(p,expected);
    CommercialRuntimePolicy.ruc((String)p.get("tax_reference"));
    return p;
  }
  private Map<String,Object> link(Identity i,String supplier) {
    return s.one("select * from cs_supplier_reference_link where entity_id=? and supplier_id=? for update",
        i.entityId(),supplier);
  }
  private void identityMatch(Map<String,Object> supplier,Map<String,Object> link) {
    var root=reference.snapshot();
    require(root!=null,"Catálogo R08 no instalado");
    require(CommercialReferenceCatalog.REVISION.equals(link.get("revision")),"Revisión no vigente");
    CommercialReferenceLinks.company(root,(String)link.get("company_id"));
    CommercialReferenceLinks.checkKnownRuc(root,(String)link.get("company_id"),(String)supplier.get("tax_reference"));
  }
  public Map<String,Object> commerce(String id,CommerceReview r) {
    var i=admin(); reviewed(r.documentsReviewed()); ref(r.evidenceRef());
    var c=s.commerce(i,id,false);
    require(Boolean.FALSE.equals(c.get("synthetic")),"Comercio sintético no convertible");
    s.activeOrderCommerce(i,id);
    require(!i.accountId().equals(c.get("owner_account")),"No se permite autoaprobación");
    var p=s.one("select * from cs_commerce_profile where commerce_id=? and entity_id=? for update",id,i.entityId());
    version(p,r.expectedVersion());
    require("PENDIENTE".equals(p.get("representation_status")),"Representación no pendiente");
    require(r.evidenceRef().equals(p.get("representation_ref")),"Referencia distinta de la registrada");
    s.db.update("update cs_commerce_profile set representation_status='VALIDADO_REAL',version=version+1 where commerce_id=? and entity_id=?",id,i.entityId());
    s.audit.append(i.entityId(),i.accountId(),"REPRESENTATION_REVIEWED_REAL",id);
    return Map.of("commerce_id",id,"status","VALIDADO_REAL","version",r.expectedVersion()+1);
  }

  public Map<String,Object> account(String id,Account r) {
    var i=admin();
    var p=supplier(i,id,r.expectedVersion()); var l=link(i,id); identityMatch(p,l);
    require(Set.of("BORRADOR","HABILITADO").contains(p.get("status")),"Proveedor suspendido; revise sus condiciones antes de declarar cuenta");
    require(r.holderRuc().equals(p.get("tax_reference")),"Titular distinto al RUC del proveedor");
    require(r.accountNumber().matches("[0-9]{8,34}"),"Formato de cuenta no admitido");
    // Preserve previous accounts and revisions; never expose plaintext in responses or audit.
    String account=id();
    s.db.update("insert into cs_supplier_account values(?,?,?,?,?,?,?)",account,id,i.entityId(),
        r.holderRuc(),cipher.encrypt(i.entityId(),account,"supplier_account",r.accountNumber()),"PEN",now());
    s.db.update("update cs_supplier set current_account_id=?,status='BORRADOR',version=version+1,validated_version=null,validation_refs=null where id=? and entity_id=?",account,id,i.entityId());
    s.db.update("update cs_supplier_reference_link set reviewed_by=null,reviewed_at=null,account_declared_by=? where supplier_id=? and entity_id=?",i.accountId(),id,i.entityId());
    s.db.update("update cs_catalog_reference_link set reviewed_by=null,reviewed_at=null where supplier_id=? and entity_id=?",id,i.entityId());
    s.revokeSupplierOperators(i,id);
    s.audit.append(i.entityId(),i.accountId(),"REAL_SUPPLIER_ACCOUNT_DECLARED",id);
    return Map.of("supplier_id",id,"status","BORRADOR","version",r.expectedVersion()+1);
  }

  public Map<String,Object> supplierReview(String id,SupplierReview r) {
    var i=admin(); reviewed(r.documentsReviewed());
    for(String v:List.of(r.identityRef(),r.taxRef(),r.authorityRef(),r.accountRef(),r.agreementRef(),r.refundRef()))ref(v);
    var p=supplier(i,id,r.expectedVersion()); var l=link(i,id); identityMatch(p,l);
    require("BORRADOR".equals(p.get("status")) && p.get("current_account_id")!=null,"Proveedor no listo para revisión");
    require(l.get("account_declared_by")!=null && !i.accountId().equals(l.get("actor_id")) && !i.accountId().equals(l.get("account_declared_by")),"Revisor debe ser distinto de quien registró cuenta y vínculo; redeclare cuenta tras cambio de condiciones");
    require(r.identityRef().equals(l.get("identity_ref")) && r.agreementRef().equals(p.get("agreement_ref"))
        && r.refundRef().equals(p.get("refund_ref")),"Documentos no coinciden con registro");
    require(!today().isBefore(((java.sql.Date)p.get("agreement_from")).toLocalDate())
        && !today().isAfter(((java.sql.Date)p.get("agreement_until")).toLocalDate()),"Convenio vencido");
    var account=s.one("select holder_reference from cs_supplier_account where id=? and entity_id=? and supplier_id=?",
        p.get("current_account_id"),i.entityId(),id);
    require(p.get("tax_reference").equals(account.get("holder_reference")),"Titular de cuenta no coincide");
    String refs=String.join(",",List.of(r.taxRef(),r.authorityRef(),r.accountRef(),r.refundRef()));
    s.db.update("update cs_supplier set status='HABILITADO',validated_version=version,validation_refs=? where id=? and entity_id=?",refs,id,i.entityId());
    s.db.update("update cs_supplier_reference_link set supplier_version=?,reviewed_by=?,reviewed_at=? where entity_id=? and supplier_id=?",
        r.expectedVersion(),i.accountId(),now(),i.entityId(),id);
    s.db.update("update cs_catalog_reference_link set reviewed_by=null,reviewed_at=null where supplier_id=? and entity_id=?",id,i.entityId());
    s.audit.append(i.entityId(),i.accountId(),"SUPPLIER_REVIEWED_REAL",id);
    return Map.of("supplier_id",id,"status","HABILITADO","version",r.expectedVersion(),"financeable",false);
  }

  private Map<String,Object> item(Identity i,String id) {
    var p=s.one("select * from cs_catalog_item where id=? and entity_id=?",id,i.entityId());
    s.supplier(i,(String)p.get("supplier_id"),false);
    return s.one("select * from cs_catalog_item where id=? and entity_id=? for update",id,i.entityId());
  }
  private Map<String,Object> itemLink(Identity i,Map<String,Object> p) {
    return s.one("select * from cs_catalog_reference_link where entity_id=? and supplier_id=? and product_id=? for update",i.entityId(),p.get("supplier_id"),p.get("id"));
  }
  public Map<String,Object> refresh(String id,ItemRefresh r) {
    var i=admin(); ref(r.priceEvidenceRef()); ref(r.stockEvidenceRef());
    var p=item(i,id); version(p,r.expectedVersion()); var l=itemLink(i,p);
    s.requireRealSupplier(s.supplier(i,(String)p.get("supplier_id"),false));
    require(r.stockBase().stripTrailingZeros().scale()<=0 && r.validUntil().toEpochMilli()>now(),"Stock o vigencia inválidos");
    require(r.priceNet().signum()>0 && r.taxRate().signum()>=0 && r.taxRate().compareTo(BigDecimal.ONE)<=0 && r.discountRate().signum()>=0 && r.discountRate().compareTo(BigDecimal.ONE)<0,"Condiciones de precio inválidas");
    var held=s.db.queryForObject("select coalesce(sum(quantity_base),0) from cs_stock_hold where product_id=? and (status='FINANCIADA' or (status='ACTIVA' and expires_at>?))",BigDecimal.class,id,now());
    require(r.stockBase().compareTo(held)>=0,"Stock menor que reservas vigentes");
    s.db.update("update cs_catalog_item set price_net=?,tax_rate=?,discount_rate=?,stock_base=?,valid_until=?,eligible=false,version=version+1 where id=? and entity_id=?",
        r.priceNet(),r.taxRate(),r.discountRate(),r.stockBase(),r.validUntil().toEpochMilli(),id,i.entityId());
    s.db.update("update cs_catalog_reference_link set price_evidence_ref=?,stock_evidence_ref=?,catalog_version=?,actor_id=?,reviewed_by=null,reviewed_at=null where product_id=? and entity_id=?",
        r.priceEvidenceRef(),r.stockEvidenceRef(),r.expectedVersion()+1,i.accountId(),id,i.entityId());
    s.audit.append(i.entityId(),i.accountId(),"REAL_SKU_TERMS_DECLARED",id);
    return Map.of("product_id",id,"status","PENDIENTE_VERIFICACION","version",r.expectedVersion()+1);
  }
  public Map<String,Object> itemReview(String id,ItemReview r) {
    var i=admin(); reviewed(r.documentsReviewed()); ref(r.priceEvidenceRef()); ref(r.stockEvidenceRef());
    var p=item(i,id); version(p,r.expectedVersion()); var l=itemLink(i,p);
    s.supplier(i,(String)p.get("supplier_id"),true);
    require(number(l,"catalog_version")==r.expectedVersion()
        && r.priceEvidenceRef().equals(l.get("price_evidence_ref"))
        && r.stockEvidenceRef().equals(l.get("stock_evidence_ref"))
        && !i.accountId().equals(l.get("actor_id"))
        && number(p,"valid_until")>now() && Boolean.FALSE.equals(p.get("eligible")),
        "SKU no conciliado, vencido o sin revisor independiente");
    s.db.update("update cs_catalog_reference_link set reviewed_by=?,reviewed_at=? where product_id=? and entity_id=?",
        i.accountId(),now(),id,i.entityId());
    s.audit.append(i.entityId(),i.accountId(),"SKU_REVIEWED_REAL",id);
    return Map.of("product_id",id,"status","REVISADO","version",r.expectedVersion(),"financeable",false);
  }

  public void operator(String id,Operator r,boolean active) {
    var i=admin(); supplier(i,id,r.expectedSupplierVersion()); link(i,id);
    if(active){
      s.supplier(i,id,true);
      s.one("select a.id from cs_membership m join cs_account a on a.id=m.account_id join cs_person p on p.id=a.person_id where m.account_id=? and m.entity_id=? and m.active=true and m.role_name='COMERCIO' and a.active=true and p.synthetic=false",r.accountId(),i.entityId());
      if(s.db.update("update cs_supplier_operator set active=true where supplier_id=? and entity_id=? and account_id=?",id,i.entityId(),r.accountId())==0)
        s.db.update("insert into cs_supplier_operator values(?,?,?,true)",id,i.entityId(),r.accountId());
    } else s.db.update("update cs_supplier_operator set active=false where supplier_id=? and entity_id=? and account_id=?",id,i.entityId(),r.accountId());
    s.audit.append(i.entityId(),i.accountId(),active?"REAL_OPERATOR_ASSIGNED":"REAL_OPERATOR_REVOKED",id);
  }
}
