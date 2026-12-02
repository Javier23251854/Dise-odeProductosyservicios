package pe.edu.utp.microcreditos.credistock.conditional;

import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

import java.math.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.*;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import tools.jackson.databind.JsonNode;

/** Pre-disbursement physical events only. Never creates credit, bank instructions or schedules. */
@Service
@Transactional
public class ConditionalGoodsService {
  public static final String POLICY="CS-GOODS-SIM-2";
  private final CommercialSupport s;
  private final ConditionalCommitmentService commitments;

  public ConditionalGoodsService(CommercialSupport s,ConditionalCommitmentService commitments) {
    this.s=s; this.commitments=commitments;
  }

  private Map<String,Object> scoped(Identity i,String caseId) {
    var g=s.one("select * from cs_conditional_goods_case where id=? and entity_id=?",caseId,i.entityId());
    commitments.scope(i,(String)g.get("commitment_id"));
    require(CryptoSupport.hash((String)g.get("order_snapshot_json")).equals(g.get("order_snapshot_hash")),"Snapshot del pedido alterado");
    verifyEvents(g);
    return g;
  }

  void verifyEvents(Map<String,Object> g) {
    String previous="0".repeat(64);
    long sequence=0;
    for (var e:s.db.queryForList("select * from cs_conditional_goods_event where case_id=? order by sequence_no",g.get("id"))) {
      long current=number(e,"sequence_no");
      require(current==++sequence && previous.equals(e.get("previous_hash")),"Cadena de entregas alterada");
      String expected=s.hash(List.of(POLICY,e.get("entity_id"),e.get("case_id"),current,
          ((Number)e.get("line_no")).intValue(),e.get("kind"),decimal(e,"quantity"),
          e.get("evidence_ref"),e.get("request_key"),e.get("request_hash"),
          e.get("actor_id"),previous,number(e,"created_at")));
      require(expected.equals(e.get("event_hash")),"Hash de evidencia física inválido");
      previous=expected;
    }
    require(sequence==number(g,"version") && previous.equals(g.get("last_hash")),"Resumen de eventos del expediente inconsistente");
  }

  public Map<String,Object> get(String caseId) {
    Identity i=s.access.current();
    var g=scoped(i,caseId);
    var result=new LinkedHashMap<String,Object>(s.lower(g));
    result.put("positions",positions(caseId));
    return result;
  }

  public Map<String,Object> open(String commitmentId,ConditionalRequests.GoodsOpen request) {
    Identity i=s.access.current();
    s.access.role(i,"ENTIDAD_ADMIN","ANALISTA","COMERCIO");
    var c=commitments.locked(i,commitmentId);
    var owner=s.commerce(i,(String)c.get("commerce_id"),false).get("owner_account");
    if ("COMERCIO".equals(i.role())) require(i.accountId().equals(owner)||s.operator(i,(String)c.get("supplier_id")),"No pertenece a este pedido");
    require("VIGENTE".equals(c.get("status")) && number(c,"expires_at")>now(),"Compromiso no vigente");
    var prior=s.db.queryForList("select * from cs_conditional_goods_case where commitment_id=? and entity_id=?",commitmentId,i.entityId());
    if (!prior.isEmpty()) {
      require(request.requestKey().equals(prior.getFirst().get("open_key"))
          && s.hash(request).equals(prior.getFirst().get("open_hash")),"El expediente ya fue abierto con otra solicitud");
      return get((String)prior.getFirst().get("id"));
    }
    var order=s.one("select * from cs_commercial_order where id=? and entity_id=? for update",c.get("order_id"),i.entityId());
    require(number(order,"current_revision")==number(c,"order_revision"),"Pedido modificado tras autorización");
    var revision=s.one("select * from cs_order_revision where order_id=? and revision=? and entity_id=?",c.get("order_id"),c.get("order_revision"),i.entityId());
    String snapshot=(String)revision.get("snapshot_json");
    var terms=s.json.readTree((String)c.get("contract_json"));
    require(snapshot.equals(terms.path("orderSnapshot").asString()),"Revisión del pedido distinta al compromiso");
    String id=id();
    s.db.update("insert into cs_conditional_goods_case(id,entity_id,commitment_id,status,order_snapshot_json,order_snapshot_hash,version,last_hash,created_by,created_at,open_key,open_hash) values(?,?,?,'ABIERTO',?,?,0,?,?,?, ?,?)",
        id,i.entityId(),commitmentId,snapshot,CryptoSupport.hash(snapshot),"0".repeat(64),i.accountId(),now(),request.requestKey(),s.hash(request));
    var lines=s.db.queryForList("select * from cs_order_line where order_id=? and revision=? order by line_no",c.get("order_id"),c.get("order_revision"));
    require(!lines.isEmpty(),"Pedido sin líneas");
    JsonNode original=s.json.readTree(snapshot).path("lines");
    require(original.isArray() && original.size()==lines.size(),"Snapshot de líneas inconsistente");
    for (int n=0;n<lines.size();n++) {
      var line=lines.get(n);
      var snapshotLine=original.get(n);
      require(snapshotLine.path("productId").asString().equals(line.get("product_id")),"Producto de revisión inconsistente");
      String unit=snapshotLine.path("baseUnit").asString();
      BigDecimal base=decimal(line,"base_quantity").setScale(3,RoundingMode.UNNECESSARY);
      require(base.signum()>0 && !unit.isBlank(),"Línea sin cantidad o unidad");
      s.db.update("insert into cs_conditional_goods_line(case_id,entity_id,line_no,product_id,base_unit,ordered_base,eligible_total) values(?,?,?,?,?,?,?)",
          id,i.entityId(),line.get("line_no"),line.get("product_id"),unit,base,decimal(line,"eligible_total"));
    }
    s.audit.append(i.entityId(),i.accountId(),"CONDITIONAL_GOODS_OPEN",id);
    return get(id);
  }

  record Qty(BigDecimal dispatched,BigDecimal accepted,BigDecimal rejected,BigDecimal returned) {
    BigDecimal pending() {return dispatched.subtract(accepted).subtract(rejected);}
  }

  private Qty quantities(String caseId,int line) {
    BigDecimal dispatch=BigDecimal.ZERO,accept=BigDecimal.ZERO,reject=BigDecimal.ZERO,returned=BigDecimal.ZERO;
    var events=s.db.queryForList("select kind,quantity from cs_conditional_goods_event where case_id=? and line_no=? order by sequence_no",caseId,line);
    for(var e:events) {
      var amount=decimal(e,"quantity");
      switch((String)e.get("kind")) {
        case "DESPACHO" -> dispatch=dispatch.add(amount);
        case "ACEPTACION" -> accept=accept.add(amount);
        case "RECHAZO" -> reject=reject.add(amount);
        case "RETORNO_PROVEEDOR" -> returned=returned.add(amount);
        default -> throw new IllegalStateException("Evento no admitido");
      }
    }
    return new Qty(dispatch,accept,reject,returned);
  }

  public List<Map<String,Object>> positions(String caseId) {
    Identity i=s.access.current();
    scoped(i,caseId);
    var result=new ArrayList<Map<String,Object>>();
    for (var l:s.db.queryForList("select * from cs_conditional_goods_line where case_id=? and entity_id=? order by line_no",caseId,i.entityId())) {
      int line=((Number)l.get("line_no")).intValue();
      Qty q=quantities(caseId,line);
      result.add(Map.of("line",line,"ordered",decimal(l,"ordered_base"),"dispatched",q.dispatched(),"accepted",q.accepted(),"rejected",q.rejected(),"returnedToSupplier",q.returned(),"pendingReceipt",q.pending()));
    }
    return result;
  }

  public Map<String,Object> movement(String caseId,ConditionalRequests.GoodsMovement request) {
    Identity i=s.access.current();
    s.access.role(i,"COMERCIO");
    var g=scoped(i,caseId);
    var c=commitments.locked(i,(String)g.get("commitment_id"));
    g=s.one("select * from cs_conditional_goods_case where id=? and entity_id=? for update",caseId,i.entityId());
    var old=s.db.queryForList("select request_hash from cs_conditional_goods_event where case_id=? and request_key=?",caseId,request.requestKey());
    if (!old.isEmpty()) {
      require(s.hash(request).equals(old.getFirst().get("request_hash")),"Clave ya utilizada para otro movimiento");
      return get(caseId);
    }
    version(g,request.expectedVersion());
    require(Set.of("VIGENTE","PARCIALMENTE_DESEMBOLSADO").contains(c.get("status")) && number(c,"expires_at")>now(),"El compromiso no está vigente");
    var owner=s.commerce(i,(String)c.get("commerce_id"),false).get("owner_account");
    boolean operator=s.operator(i,(String)c.get("supplier_id"));
    if(request.kind()==ConditionalRequests.MovementKind.DESPACHO || request.kind()==ConditionalRequests.MovementKind.RETORNO_PROVEEDOR)
      require(operator,"El despacho corresponde al proveedor");
    else require(i.accountId().equals(owner),"Solo el titular confirma recepción");
    var line=s.one("select * from cs_conditional_goods_line where case_id=? and entity_id=? and line_no=?",caseId,i.entityId(),request.line());
    BigDecimal q=request.quantity().setScale(3,RoundingMode.UNNECESSARY);
    require(q.signum()>0,"Cantidad inválida");
    if ("NIU".equals(line.get("base_unit")))
      require(q.stripTrailingZeros().scale()<=0,"Unidad NIU no admite fracciones");
    Qty prior=quantities(caseId,request.line());
    String next;
    switch(request.kind()) {
      case DESPACHO -> {
        require(prior.accepted().add(prior.pending()).add(q).compareTo(decimal(line,"ordered_base"))<=0,"Despacho supera saldo pendiente del pedido");
        var product=s.one("select * from cs_catalog_item where id=? and entity_id=? for update",line.get("product_id"),i.entityId());
        BigDecimal other=s.db.queryForObject("select coalesce(sum(quantity_base),0) from cs_stock_hold where product_id=? and not(order_id=? and revision=?) and (status='FINANCIADA' or (status='ACTIVA' and expires_at>?))",BigDecimal.class,line.get("product_id"),c.get("order_id"),c.get("order_revision"),now());
        require(decimal(product,"stock_base").subtract(other).compareTo(q)>=0,"Stock físico insuficiente");
        s.db.update("update cs_catalog_item set stock_base=stock_base-?,version=version+1 where id=? and entity_id=?",q,line.get("product_id"),i.entityId());
        var holds=s.db.queryForList("select * from cs_stock_hold where order_id=? and revision=? and product_id=? for update",c.get("order_id"),c.get("order_revision"),line.get("product_id"));
        require(!holds.isEmpty(),"No existe reserva física del pedido");
        {
          var hold=holds.getFirst();
          require(Set.of("ACTIVA","FINANCIADA").contains(hold.get("status")),"Reserva comercial de stock no disponible");
          BigDecimal balance=decimal(hold,"quantity_base").subtract(q);
          require(balance.signum()>=0,"Despacho excede reserva comercial");
          s.db.update("update cs_stock_hold set quantity_base=?,status=? where order_id=? and revision=? and product_id=?",balance,balance.signum()==0?"CONSUMIDA":"ACTIVA",c.get("order_id"),c.get("order_revision"),line.get("product_id"));
        }
        next="DESPACHO_REGISTRADO";
      }
      case ACEPTACION -> {
        require(prior.pending().compareTo(q)>=0,"No se puede aceptar más de lo pendiente de recepción");
        boolean complete=true;
        for (var l:s.db.queryForList("select line_no,ordered_base from cs_conditional_goods_line where case_id=?",caseId)) {
          int n=((Number)l.get("line_no")).intValue();
          Qty pos=quantities(caseId,n);
          BigDecimal accepted=pos.accepted().add(n==request.line()?q:BigDecimal.ZERO);
          if(accepted.compareTo(decimal(l,"ordered_base"))<0) complete=false;
        }
        next=complete?"CONFORME_TOTAL":"RECEPCION_PARCIAL";
      }
      case RECHAZO -> {
        require(prior.pending().compareTo(q)>=0,"No se puede rechazar más de lo pendiente de recepción");
        next="RECHAZO_PARCIAL";
      }
      case RETORNO_PROVEEDOR -> {
        require(prior.rejected().subtract(prior.returned()).compareTo(q)>=0,"El retorno no puede superar los rechazos pendientes");
        next="RECHAZO_PARCIAL"; // Evidence only; never refunds or restocks automatically.
      }
      default -> throw new IllegalArgumentException("Movimiento no soportado");
    }
    String eventId=id();long sequence=number(g,"version")+1;long instant=now();
    String hash=s.hash(List.of(POLICY,i.entityId(),caseId,sequence,request.line(),request.kind().name(),q,request.evidenceRef(),request.requestKey(),s.hash(request),i.accountId(),g.get("last_hash"),instant));
    s.db.update("insert into cs_conditional_goods_event(id,entity_id,case_id,commitment_id,sequence_no,line_no,kind,quantity,evidence_ref,actor_id,request_key,request_hash,previous_hash,event_hash,created_at) values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
        eventId,i.entityId(),caseId,g.get("commitment_id"),sequence,request.line(),request.kind().name(),q,request.evidenceRef(),i.accountId(),request.requestKey(),s.hash(request),g.get("last_hash"),hash,instant);
    require(s.db.update("update cs_conditional_goods_case set status=?,version=?,last_hash=? where id=? and entity_id=? and version=?",next,sequence,hash,caseId,i.entityId(),number(g,"version"))==1,"Actualización concurrente de expediente");
    s.audit.append(i.entityId(),i.accountId(),"CONDITIONAL_GOODS_"+request.kind().name(),eventId);
    return get(caseId);
  }
}
