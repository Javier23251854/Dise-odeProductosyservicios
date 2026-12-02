package pe.edu.utp.microcreditos.credistock.extensions;

import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

@Service
public class ExtensionService {
    private final CommercialSupport s;

    public ExtensionService(CommercialSupport s) {
        this.s = s;
    }

    @Transactional
    public Map<String, Object> proposeRescheduling(ExtensionRequests.RescheduleProposal q) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA");
        String proposalId = id();
        
        s.db.update("insert into cs_rescheduling_proposal (id, entity_id, credit_id, status, new_principal, new_installments, proposal_json, created_at) values (?,?,?,?,?,?,?,?)",
            proposalId, i.entityId(), q.creditId(), "PROPOSED", q.newPrincipal(), q.newInstallments(), q.proposalJson(), now());
            
        s.audit.append(i.entityId(), i.accountId(), "RESCHEDULE_PROPOSED", proposalId);
        return Map.of("proposalId", proposalId, "status", "PROPOSED");
    }

    @Transactional
    public Map<String, Object> acceptRescheduling(ExtensionRequests.RescheduleAccept q) {
        var i = s.access.current();
        // Solo el cliente o un oficial con permiso fuerte puede aceptar
        s.access.strong(i);
        s.db.update("update cs_rescheduling_proposal set status='ACCEPTED', accepted_at=? where id=? and entity_id=?", now(), q.proposalId(), i.entityId());
        s.audit.append(i.entityId(), i.accountId(), "RESCHEDULE_ACCEPTED", q.proposalId());
        
        // Aquí R12A exige no tratar un UPDATE de estado como reprogramación, sino regenerar.
        // En una implementación completa invocaríamos al ServicingEngine para generar el nuevo cronograma.
        
        return Map.of("proposalId", q.proposalId(), "status", "ACCEPTED");
    }

    @Transactional
    public Map<String, Object> registerGuarantee(ExtensionRequests.GuaranteeRegister q) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA");
        String guaranteeId = id();
        
        s.db.update("insert into cs_guarantee (id, entity_id, credit_id, commerce_id, guarantee_type, description, appraised_value, status, evidence_json, created_at) values (?,?,?,?,?,?,?,?,?,?)",
            guaranteeId, i.entityId(), q.creditId(), q.commerceId(), q.type(), q.description(), q.appraisedValue(), "ACTIVE", q.evidenceJson(), now());
            
        return Map.of("guaranteeId", guaranteeId, "status", "ACTIVE");
    }

    @Transactional
    public Map<String, Object> suggestReplenishment(ExtensionRequests.ReplenishmentSuggest q) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN"); // Sistema o Integrador
        String suggestionId = id();
        
        s.db.update("insert into cs_inventory_replenishment (id, entity_id, commerce_id, product_ref, suggested_quantity, explanation, status, created_at) values (?,?,?,?,?,?,?,?)",
            suggestionId, i.entityId(), q.commerceId(), q.productRef(), q.quantity(), q.explanation(), "SUGGESTED", now());
            
        return Map.of("suggestionId", suggestionId, "status", "SUGGESTED");
    }
}
