package pe.edu.utp.microcreditos.credistock.billing;
import java.util.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

@Service
public class BillingService {
    private final CommercialSupport s;
    public BillingService(CommercialSupport s) { this.s = s; }

    @Transactional
    public Map<String, Object> recordEvent(BillingRequests.EventCreate q) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN", "INTEGRADOR"); 
        
        long currentTime = now();
        
        // R10A: El precio aplicable debe salir de esa poltica
        var agreements = s.db.queryForList("select unit_price, currency from cs_billing_agreement where entity_id=? and commerce_id=? and event_type=? and valid_from <= ? and valid_until >= ? and status in ('ACTIVE', 'SYNTHETIC')",
            i.entityId(), q.commerceId(), q.eventType(), currentTime, currentTime);
            
        require(!agreements.isEmpty(), "No existe un convenio comercial (ni sintético) activo para este evento");
        
        BigDecimal unitPrice = (BigDecimal) agreements.get(0).get("unit_price");
        String currency = (String) agreements.get(0).get("currency");
        
        String eventId = id();
        String month = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"));
        var total = unitPrice.multiply(q.quantity());
        
        s.db.update("insert into cs_billing_event (id, entity_id, commerce_id, event_type, unit_price, quantity, total_amount, currency, billed_month, status, created_at) values (?,?,?,?,?,?,?,?,?,?,?)",
            eventId, i.entityId(), q.commerceId(), q.eventType(), unitPrice, q.quantity(), total, currency, month, "UNBILLED", currentTime);
            
        return Map.of("eventId", eventId, "totalAmount", total, "currency", currency);
    }
}
