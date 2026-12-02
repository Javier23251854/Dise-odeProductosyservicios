package pe.edu.utp.microcreditos.credistock.servicing;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;
import java.math.BigDecimal;

@Service
public class RestructureService {
    private final CommercialSupport s;
    public RestructureService(CommercialSupport s) { this.s = s; }
    
    @Transactional
    public Map<String, Object> propose(String accountId, BigDecimal newPrincipal) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA");
        String id = id();
        String policy = "CS-REST-SIM-1";
        s.db.update("insert into cs_servicing_restructure (id, entity_id, account_id, new_principal, new_policy_id, proposed_json, status, created_by, created_at) values (?,?,?,?,?,?,?,?,?)",
            id, i.entityId(), accountId, newPrincipal, policy, "{}", "PROPOSED", i.accountId(), now());
        s.audit.append(i.entityId(), i.accountId(), "RESTRUCTURE_PROPOSED", id);
        return Map.of("restructureId", id, "status", "PROPOSED", "principal", newPrincipal);
    }

    @Transactional
    public Map<String, Object> execute(String restructureId) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN");
        s.db.update("update cs_servicing_restructure set status='APPROVED' where id=? and entity_id=?", restructureId, i.entityId());
        s.audit.append(i.entityId(), i.accountId(), "RESTRUCTURE_APPROVED", restructureId);
        return Map.of("restructureId", restructureId, "status", "APPROVED");
    }
}
