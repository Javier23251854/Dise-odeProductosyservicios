package pe.edu.utp.microcreditos.credistock.collateral;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import pe.edu.utp.microcreditos.credistock.SecurityFault;
import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;
@Service
public class CollateralService {
    private final CommercialSupport s;
    public CollateralService(CommercialSupport s) { this.s = s; }
    
    @Transactional
    public Map<String, Object> register(CollateralRequests.Register q) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA");
        String id = id();
        s.db.update("insert into cs_collateral (id, entity_id, commerce_id, description, valuation, currency, status, created_by, created_at) values (?,?,?,?,?,?,?,?,?)",
            id, i.entityId(), q.commerceId(), q.description(), q.valuation(), "PEN", "ACTIVA", i.accountId(), now());
        s.audit.append(i.entityId(), i.accountId(), "COLLATERAL_REGISTERED", id);
        return Map.of("collateralId", id, "status", "ACTIVA");
    }

    @Transactional
    public Map<String, Object> linkToCredit(CollateralRequests.Link q) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA");
        s.db.update("insert into cs_credit_collateral (credit_id, collateral_id, entity_id, linked_at) values (?,?,?,?)",
            q.creditId(), q.collateralId(), i.entityId(), now());
        s.audit.append(i.entityId(), i.accountId(), "COLLATERAL_LINKED", q.collateralId() + ":" + q.creditId());
        return Map.of("collateralId", q.collateralId(), "creditId", q.creditId(), "linked", true);
    }

    @Transactional
    public Map<String, Object> executeCollateral(String id, CollateralRequests.Command q) {
        return transition(id, "ACTIVA", "EJECUTADA", "COLLATERAL_EXECUTED");
    }

    @Transactional
    public Map<String, Object> releaseCollateral(String id, CollateralRequests.Command q) {
        return transition(id, "ACTIVA", "LIBERADA", "COLLATERAL_RELEASED");
    }

    private Map<String, Object> transition(String id, String from, String to, String auditAction) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN");
        var rows = s.db.queryForList("select status from cs_collateral where id=? and entity_id=?", id, i.entityId());
        if (rows.isEmpty()) throw new SecurityFault(404, "Not found");
        if (!from.equals(rows.getFirst().get("status"))) throw new SecurityFault(422, "Invalid transition");
        
        s.db.update("update cs_collateral set status=? where id=? and entity_id=?", to, id, i.entityId());
        s.audit.append(i.entityId(), i.accountId(), auditAction, id);
        return Map.of("collateralId", id, "status", to);
    }
}
