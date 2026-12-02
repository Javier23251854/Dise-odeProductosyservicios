package pe.edu.utp.microcreditos.credistock;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
public class ProtectedRecords {
    private final JdbcTemplate db;private final AccessContext access;private final FieldCipher cipher;private final AuditTrail audit;
    public ProtectedRecords(JdbcTemplate db,AccessContext access,FieldCipher cipher,AuditTrail audit){this.db=db;this.access=access;this.cipher=cipher;this.audit=audit;}
    public record Evidence(String id,String commerceId,String dni,String nombre,long version,boolean synthetic) { }
    private Map<String,Object> scoped(Identity i,String id){
        var rows=db.queryForList("select * from cs_evidence where id=? and entity_id=? for update",id,i.entityId());
        if(rows.isEmpty())throw SecurityFault.missing();var r=rows.get(0);
        if(i.role().equals("COMERCIO") && !i.accountId().equals(r.get("owner_account")))throw SecurityFault.missing();
        return r;
    }
    private Evidence view(Identity i,Map<String,Object> r){
        String id=(String)r.get("id");return new Evidence(id,(String)r.get("commerce_id"),cipher.decrypt(i.entityId(),id,"dni",(String)r.get("dni_cipher")),cipher.decrypt(i.entityId(),id,"nombre",(String)r.get("name_cipher")),((Number)r.get("version")).longValue(),(Boolean)r.get("synthetic"));
    }
    @Transactional public List<Map<String,Object>> commerces(){
        var i=access.current();access.role(i,"ENTIDAD_ADMIN","ANALISTA","COMERCIO");
        return i.role().equals("COMERCIO")?db.queryForList("select id,synthetic from cs_commerce where entity_id=? and owner_account=?",i.entityId(),i.accountId()):db.queryForList("select id,synthetic from cs_commerce where entity_id=?",i.entityId());
    }
    @Transactional public List<Map<String,Object>> list(){
        var i=access.current();access.role(i,"ENTIDAD_ADMIN","ANALISTA","COMERCIO");
        var rows=i.role().equals("COMERCIO")?db.queryForList("select id,commerce_id,version,synthetic from cs_evidence where entity_id=? and owner_account=?",i.entityId(),i.accountId()):db.queryForList("select id,commerce_id,version,synthetic from cs_evidence where entity_id=?",i.entityId());
        audit.append(i.entityId(),i.accountId(),"EVIDENCE_LIST","evidence");return rows;
    }
    @Transactional public Evidence read(String id,boolean export){
        var i=access.current();access.role(i,"ENTIDAD_ADMIN","ANALISTA","COMERCIO");var r=scoped(i,id);
        if(export)access.strong(i);var result=view(i,r);
        audit.append(i.entityId(),i.accountId(),export?"EVIDENCE_EXPORT":"EVIDENCE_READ",id);return result;
    }
    @Transactional public Evidence create(String commerce,String dni,String name,boolean synthetic){
        var i=access.current();access.role(i,"ENTIDAD_ADMIN","ANALISTA");validate(name,synthetic);
        var rows=db.queryForList("select * from cs_commerce where id=? and entity_id=?",commerce,i.entityId());if(rows.isEmpty())throw SecurityFault.missing();
        var indexes=cipher.identityIndexes(i.entityId(),dni);String id=UUID.randomUUID().toString();
        db.update("insert into cs_evidence (id, entity_id, owner_account, commerce_id, dni_cipher, name_cipher, synthetic, version) values(?,?,?,?,?,?,?,?)",id,i.entityId(),rows.get(0).get("owner_account"),commerce,cipher.encrypt(i.entityId(),id,"dni",dni),cipher.encrypt(i.entityId(),id,"nombre",name),true,0L);
        indexes.forEach((k,h)->db.update("insert into cs_identity_index values(?,?,?,?)",i.entityId(),k,h,id));
        audit.append(i.entityId(),i.accountId(),"EVIDENCE_CREATED",id);return view(i,scoped(i,id));
    }
    @Transactional public Evidence update(String id,String dni,String name,long expectedVersion,boolean synthetic){
        var i=access.current();access.role(i,"ENTIDAD_ADMIN","ANALISTA");var r=scoped(i,id);validate(name,synthetic);
        if(((Number)r.get("version")).longValue()!=expectedVersion)throw new SecurityFault(409,"Versión del expediente desactualizada");
        var indexes=cipher.identityIndexes(i.entityId(),dni);
        db.update("update cs_evidence set dni_cipher=?,name_cipher=?,version=version+1 where id=? and entity_id=?",cipher.encrypt(i.entityId(),id,"dni",dni),cipher.encrypt(i.entityId(),id,"nombre",name),id,i.entityId());
        db.update("delete from cs_identity_index where evidence_id=? and entity_id=?",id,i.entityId());
        indexes.forEach((k,h)->db.update("insert into cs_identity_index values(?,?,?,?)",i.entityId(),k,h,id));
        audit.append(i.entityId(),i.accountId(),"EVIDENCE_UPDATED",id);return view(i,scoped(i,id));
    }
    private void validate(String name,boolean synthetic){
        if(!synthetic || name==null || !name.startsWith("SIM-") || name.length()>100)throw new SecurityFault(400,"Esta entrega admite nombres de prueba SIM- y datos marcados sintéticos");
    }
    @Transactional public Evidence rotate(String id){
        var i=access.current();access.role(i,"ENTIDAD_ADMIN");access.strong(i);var r=scoped(i,id);var plain=view(i,r);
        db.update("update cs_evidence set dni_cipher=?,name_cipher=?,version=version+1 where id=? and entity_id=?",cipher.encrypt(i.entityId(),id,"dni",plain.dni()),cipher.encrypt(i.entityId(),id,"nombre",plain.nombre()),id,i.entityId());
        // Retiene índices históricos mientras sus claves estén en el anillo; añade los nuevos.
        cipher.identityIndexes(i.entityId(),plain.dni()).forEach((key,h)->{
            if(db.queryForObject("select count(*) from cs_identity_index where evidence_id=? and key_id=?",Integer.class,id,key)==0)
                db.update("insert into cs_identity_index values(?,?,?,?)",i.entityId(),key,h,id);
        });
        audit.append(i.entityId(),i.accountId(),"EVIDENCE_REENCRYPTED",id);return view(i,scoped(i,id));
    }
    @Transactional public String consent(String purpose,String version,boolean granted){
        var i=access.current();if(!purpose.equals("MARKETING") || !version.equals("PRIV-SIM-1"))throw new SecurityFault(400,"Finalidad o aviso no reconocido");
        String id=UUID.randomUUID().toString();db.update("insert into cs_consent values(?,?,?,?,?,?,?)",id,i.entityId(),i.accountId(),purpose,version,granted,System.currentTimeMillis());
        audit.append(i.entityId(),i.accountId(),granted?"CONSENT_GRANTED":"CONSENT_WITHDRAWN",id);return id;
    }
    @Transactional public List<Map<String,Object>> consents(){var i=access.current();return db.queryForList("select id,purpose,notice_version,granted,created_at from cs_consent where entity_id=? and account_id=? order by created_at,id",i.entityId(),i.accountId());}
    @Transactional public String privacyRequest(String type){
        var i=access.current();if(!Set.of("ACCESO","RECTIFICACION","SUPRESION","OPOSICION").contains(type))throw new SecurityFault(400,"Tipo de solicitud inválido");
        String id=UUID.randomUUID().toString();db.update("insert into cs_privacy_request values(?,?,?,?,?,?)",id,i.entityId(),i.accountId(),type,"RECIBIDA",System.currentTimeMillis());
        audit.append(i.entityId(),i.accountId(),"PRIVACY_REQUESTED",id);return id;
    }
    @Transactional public List<Map<String,Object>> privacyRequests(){var i=access.current();return db.queryForList("select id,request_type,status,created_at from cs_privacy_request where entity_id=? and account_id=?",i.entityId(),i.accountId());}
    @Transactional public AuditTrail.Checkpoint checkpoint(){var i=access.current();access.role(i,"ENTIDAD_ADMIN","AUDITOR");access.strong(i);return audit.checkpoint(i.entityId());}
    @Transactional public boolean verify(AuditTrail.Checkpoint checkpoint){var i=access.current();access.role(i,"ENTIDAD_ADMIN","AUDITOR");access.strong(i);return audit.verify(i.entityId(),checkpoint);}
    @Transactional public List<Map<String,Object>> events(){var i=access.current();access.role(i,"ENTIDAD_ADMIN","AUDITOR");return db.queryForList("select entity_id,sequence_no,occurred_at,actor_id,action_name,resource_id,correlation_id,key_id,previous_mac,event_mac from cs_audit_event where entity_id=? order by sequence_no",i.entityId());}
}
