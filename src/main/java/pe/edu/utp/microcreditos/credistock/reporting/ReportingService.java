package pe.edu.utp.microcreditos.credistock.reporting;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;

@Service
public class ReportingService {
    private final CommercialSupport s;
    public ReportingService(CommercialSupport s) { this.s = s; }

    @Transactional
    public Map<String, Object> portfolioSummary() {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN", "AUDITOR");
        
        // Sum active principal across the entity from DELTA entries
        var principal = s.db.queryForObject("select coalesce(sum(e.delta), 0) from cs_servicing_entry e join cs_servicing_account a on e.account_id=a.id where a.entity_id=? and e.component='CAPITAL' and a.status='ACTIVA_SIMULACION'", java.math.BigDecimal.class, i.entityId());
        var overdue = s.db.queryForObject("select coalesce(sum(e.delta), 0) from cs_servicing_entry e join cs_servicing_account a on e.account_id=a.id where a.entity_id=? and e.component='MORA' and a.status='ACTIVA_SIMULACION'", java.math.BigDecimal.class, i.entityId());
        
        // Count active credits
        var activeCredits = s.db.queryForObject("select count(*) from cs_servicing_account where entity_id=? and status='ACTIVA_SIMULACION'", Long.class, i.entityId());
        
        return Map.of("activeCredits", activeCredits, "totalPrincipal", principal, "totalOverdue", overdue, "asOf", System.currentTimeMillis());
    }
}
