package pe.edu.utp.microcreditos.credistock.sync;

import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.*;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

@Service
public class SyncService {
    
    private final CommercialSupport s;

    public SyncService(CommercialSupport s) {
        this.s = s;
    }

    @Transactional
    public Map<String, Object> uploadDraft(SyncRequests.DraftUpload q) {
        var i = s.access.current();
        String draftId = id();
        
        // TTL de 7 dias (R08B)
        long clientTs = q.clientTimestamp();
        require(System.currentTimeMillis() - clientTs < 7 * 24 * 3600 * 1000L, "El borrador ha expirado (TTL > 7 días)");

        s.db.update("insert into cs_offline_draft (id, entity_id, actor_id, action_type, payload_json, client_timestamp, status, server_timestamp) values (?,?,?,?,?,?,?,?)",
            draftId, i.entityId(), i.accountId(), q.actionType(), s.encode(q.payload()), q.clientTimestamp(), "PENDING", System.currentTimeMillis());

        return Map.of("status", "SAVED", "draftId", draftId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getPendingDrafts() {
        var i = s.access.current();
        return s.db.queryForList("select id, action_type, payload_json, client_timestamp, status from cs_offline_draft where actor_id=? and entity_id=? and status='PENDING' order by client_timestamp asc", i.accountId(), i.entityId());
    }

    @Transactional
    public Map<String, Object> discardDraft(String draftId) {
        var i = s.access.current();
        s.db.update("update cs_offline_draft set status='DISCARDED', server_timestamp=? where id=? and actor_id=?", System.currentTimeMillis(), draftId, i.accountId());
        return Map.of("status", "DISCARDED");
    }
    
    @Transactional
    public Map<String, Object> executeDrafts() {
        var i = s.access.current();
        var drafts = s.db.queryForList("select id, action_type, payload_json, client_timestamp, status from cs_offline_draft where actor_id=? and entity_id=? and status='PENDING' order by client_timestamp asc for update skip locked", i.accountId(), i.entityId());
        
        int processed = 0;
        int blocked = 0;
        List<String> blockedIds = new ArrayList<>();
        
        for (var draft : drafts) {
            String draftId = (String) draft.get("id");
            String actionType = (String) draft.get("action_type");
            
            // R08B: No confirmar un pago o crédito desde una copia offline.
            if ("CONFIRM_PAYMENT".equals(actionType) || "CONFIRM_CREDIT".equals(actionType) || "PAYMENT".equals(actionType)) {
                s.db.update("update cs_offline_draft set status='REQUIRES_ONLINE_CONFIRMATION', server_timestamp=? where id=?", System.currentTimeMillis(), draftId);
                blocked++;
                blockedIds.add(draftId);
            } else {
                // Execute logic (revalidations should happen in the domain services but here we just mark as PROCESSED for non-critical)
                // En un caso real llamaríamos al controlador de dominio inyectando el payload.
                s.db.update("update cs_offline_draft set status='PROCESSED', server_timestamp=? where id=?", System.currentTimeMillis(), draftId);
                processed++;
            }
        }
        
        return Map.of(
            "status", "SYNC_COMPLETED",
            "processedCount", processed,
            "blockedCount", blocked,
            "blockedDrafts", blockedIds
        );
    }
}
