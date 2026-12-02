package pe.edu.utp.microcreditos.credistock;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
/**
 * Auditoría Inmutable por Entidad (Tenant) con HMAC en Cadena.
 *
 * ALCANCE Y MECANISMO:
 * - Cada acción crítica genera un evento con una firma HMAC que incluye el HMAC del evento anterior,
 *   garantizando la inmutabilidad secuencial (Forward Secrecy).
 * - Los Checkpoints permiten consolidar la confianza y descartar historial validado hasta la fecha
 *   por observadores externos.
 * - Las llaves de cifrado se mantienen separadas: "audit" para firmas de eventos.
 * - Este rastro audita el "quién, cuándo, qué" (actor, time, resource_id). La lógica de negocio
 *   o detalles JSON deben almacenarse en la tabla funcional y referenciarse aquí usando identificadores.
 */
@Service
public class AuditTrail {
    @org.springframework.beans.factory.annotation.Value("${medudhai.ms4.capture-enabled:false}")
    private boolean ms4CaptureEnabled;
    private final JdbcTemplate db; private final KeyRing keys;
    public AuditTrail(JdbcTemplate db,KeyRing keys){this.db=db;this.keys=keys;}
    @Transactional
    public void append(String tenant,String actor,String action,String resource) {
        if(!action.matches("[A-Z_]{1,60}") || !resource.matches("[A-Za-z0-9_-]{1,80}")) throw new IllegalArgumentException("Solo identificadores en auditoría");
        Map<String,Object> head=db.queryForMap("select * from cs_audit_head where entity_id=? for update",tenant);
        long seq=((Number)head.get("sequence_no")).longValue()+1, now=System.currentTimeMillis();
        String previous=(String)head.get("last_mac"), key=keys.active("audit"),correlation=UUID.randomUUID().toString();
        String mac=sign(tenant,seq,now,actor,action,resource,correlation,key,previous);
        db.update("insert into cs_audit_event values(?,?,?,?,?,?,?,?,?,?)",tenant,seq,now,actor,action,resource,correlation,key,previous,mac);
        db.update("update cs_audit_head set sequence_no=?,last_mac=? where entity_id=?",seq,mac,tenant);
        // Same transaction as the business change and audit append: rollback removes the event.
        // Only invalidation metadata is published; no balances, PII or ledger data enter RabbitMQ.
        if (ms4CaptureEnabled && (action.startsWith("SUPPLIER_") ||
                action.equals("SERVICE_ENTRY") || action.equals("SERVICE_REVISION") || action.equals("SERVICE_OPEN"))) {
            String topic=action.startsWith("SUPPLIER_") ? "commercial.suppliers.v1" : "reporting.portfolio.v1";
            db.update("insert into cs_ms4_outbox(event_id,entity_id,topic,action_name,resource_id,audit_sequence,created_at) values(?,?,?,?,?,?,?)",
                UUID.randomUUID().toString(),tenant,topic,action,resource,seq,now);
        }
        if (ms4CaptureEnabled && (action.equals("SERVICE_ENTRY") || action.equals("SERVICE_REVISION") || action.equals("SERVICE_OPEN") ||
                action.equals("CONDITIONAL_PRINCIPAL_CONFIRMED") || action.equals("CONDITIONAL_PAYMENT_SIMULATED") ||
                action.equals("CONDITIONAL_TRANCHE_ADJUSTMENT_APPLIED") || action.equals("CONDITIONAL_TRANCHE_REFUND_RECEIPT_SIMULATED"))) {
            db.update("insert into cs_ms4_outbox(event_id,entity_id,topic,action_name,resource_id,audit_sequence,created_at) values(?,?,?,?,?,?,?)",
                UUID.randomUUID().toString(),tenant,"financial.position.v1",action,resource,seq,now);
        }
    }
    private String sign(String tenant,long seq,long time,String actor,String action,String resource,String correlation,String key,String previous){
        return HexFormat.of().formatHex(CryptoSupport.mac(keys.key("audit",key),CryptoSupport.canonical("audit-v1",tenant,""+seq,""+time,actor,action,resource,correlation,key,previous)));
    }
    public record Checkpoint(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=36) String entityId,@jakarta.validation.constraints.Min(0) long sequence,@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Pattern(regexp="[0-9a-f]{64}") String mac,@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Pattern(regexp="[A-Za-z0-9_-]{1,40}") String keyId,@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Pattern(regexp="[0-9a-f]{64}") String signature) { }
    @Transactional
    public Checkpoint checkpoint(String tenant) {
        Map<String,Object> h=db.queryForMap("select * from cs_audit_head where entity_id=? for update",tenant);
        long seq=((Number)h.get("sequence_no")).longValue();String mac=(String)h.get("last_mac"),key=keys.active("audit");
        return new Checkpoint(tenant,seq,mac,key,checkpointSignature(tenant,seq,mac,key));
    }
    private String checkpointSignature(String tenant,long seq,String mac,String key) {
        return HexFormat.of().formatHex(CryptoSupport.mac(keys.key("audit",key),CryptoSupport.canonical("checkpoint-v1",tenant,""+seq,mac,key)));
    }
    @Transactional
    public boolean verify(String tenant,Checkpoint external) {
        Map<String,Object> head=db.queryForMap("select * from cs_audit_head where entity_id=? for update",tenant);
        if(external==null || !tenant.equals(external.entityId()) || !CryptoSupport.equal(external.signature(),checkpointSignature(tenant,external.sequence(),external.mac(),external.keyId())))return false;
        long seq=0;String last="0".repeat(64);boolean matched=external.sequence()==0 && external.mac().equals(last);
        for(Map<String,Object> e:db.queryForList("select * from cs_audit_event where entity_id=? order by sequence_no",tenant)) {
            seq++;if(seq!=((Number)e.get("sequence_no")).longValue() || !last.equals(e.get("previous_mac")))return false;
            String mac=sign(tenant,seq,((Number)e.get("occurred_at")).longValue(),(String)e.get("actor_id"),(String)e.get("action_name"),(String)e.get("resource_id"),(String)e.get("correlation_id"),(String)e.get("key_id"),last);
            if(!CryptoSupport.equal(mac,(String)e.get("event_mac")))return false;last=mac;
            if(seq==external.sequence()) matched=CryptoSupport.equal(last,external.mac());
        }
        return matched && seq==((Number)head.get("sequence_no")).longValue() && last.equals(head.get("last_mac"));
    }
}
