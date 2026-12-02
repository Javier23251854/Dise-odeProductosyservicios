package pe.edu.utp.microcreditos.credistock.reporting;

import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

@Service
public class TrackingService {
    private final CommercialSupport s;

    public TrackingService(CommercialSupport s) {
        this.s = s;
    }

    @Transactional
    public Map<String, Object> createCohort(String name, long windowStart, long windowEnd) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA");
        String cohortId = id();
        
        s.db.update("insert into cs_portfolio_cohort (id, entity_id, name, observation_window_start, observation_window_end, created_at) values (?,?,?,?,?,?)",
            cohortId, i.entityId(), name, windowStart, windowEnd, now());
            
        return Map.of("cohortId", cohortId, "status", "CREATED");
    }

    @Transactional
    public Map<String, Object> generateAlert(String cohortId, String recipientRole, String message) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN");
        String alertId = id();
        
        s.db.update("insert into cs_tracking_alert (id, entity_id, cohort_id, recipient_role, message, status, created_at) values (?,?,?,?,?,?,?)",
            alertId, i.entityId(), cohortId, recipientRole, message, "PENDING", now());
            
        return Map.of("alertId", alertId, "status", "PENDING");
    }
}
