package pe.edu.utp.microcreditos.credistock.support;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

@Service
public class SupportService {
    private final CommercialSupport s;
    public SupportService(CommercialSupport s) { this.s = s; }

    @Transactional
    public Map<String, Object> createTicket(SupportRequests.TicketCreate q) {
        var i = s.access.current();
        String ticketId = id();
        long now = now();
        
        // R09A: Asignar responsable (ej. el analista que lo crea)
        String assigneeId = i.role().equals("ANALISTA") ? i.accountId() : null;
        
        s.db.update("insert into cs_support_ticket (id, entity_id, account_id, ticket_type, status, subject, actor_id, created_at, updated_at, credit_id, assignee_id, due_date, evidence_json, contact_channel) values (?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
            ticketId, i.entityId(), q.accountId(), q.type(), "OPEN", q.subject(), i.accountId(), now, now, q.creditId(), assigneeId, q.dueDate(), q.evidenceJson(), q.contactChannel());
            
        s.audit.append(i.entityId(), i.accountId(), "TICKET_CREATED", ticketId);
        return Map.of("ticketId", ticketId, "status", "OPEN");
    }

    @Transactional
    public Map<String, Object> resolveTicket(String ticketId, SupportRequests.TicketResolve q) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA");
        s.db.update("update cs_support_ticket set status='RESOLVED', resolution=?, updated_at=? where id=? and entity_id=?", q.resolution(), now(), ticketId, i.entityId());
        s.audit.append(i.entityId(), i.accountId(), "TICKET_RESOLVED", ticketId);
        return Map.of("ticketId", ticketId, "status", "RESOLVED");
    }
    
    @Transactional
    public Map<String, Object> registerCollectionNotice(SupportRequests.CollectionNotice q) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA");
        String noticeId = id();
        
        s.db.update("insert into cs_collection_notice (id, entity_id, credit_id, ticket_id, status, amount_due, created_at, sent_at) values (?,?,?,?,?,?,?,?)",
            noticeId, i.entityId(), q.creditId(), q.ticketId(), q.status(), q.amountDue(), now(), "SIMULADO".equals(q.status()) ? null : now());
            
        return Map.of("noticeId", noticeId, "status", q.status());
    }
    
    @Transactional
    public void invalidateObsoleteNotices(String creditId) {
        var i = s.access.current();
        // R09A: un saldo corregido invalida avisos improcedentes.
        s.db.update("update cs_collection_notice set status='INVALIDADO' where credit_id=? and entity_id=? and status in ('SIMULADO', 'ENVIADO')", creditId, i.entityId());
    }
}
