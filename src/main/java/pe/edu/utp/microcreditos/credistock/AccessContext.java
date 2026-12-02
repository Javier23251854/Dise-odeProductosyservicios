package pe.edu.utp.microcreditos.credistock;
import java.util.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
@Component
public class AccessContext {
    record PresentedBearer(String hash){}
    private final JdbcTemplate db;
    public AccessContext(JdbcTemplate db){this.db=db;}
    /** Invocar dentro de la transacción de servicio: serializa con revocación de sesión. */
    public Identity current() {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        if(auth==null || !(auth.getPrincipal() instanceof Identity identity))throw SecurityFault.invalid();
        var account=db.queryForList("select active from cs_account where id=? for update",identity.accountId());
        if(account.isEmpty() || !Boolean.TRUE.equals(account.get(0).get("active")))throw SecurityFault.invalid();
        var rows=db.queryForList("select * from cs_session where id=? and account_id=? and revoked=false and expires_at>? for update",identity.sessionId(),identity.accountId(),System.currentTimeMillis());
        if(rows.isEmpty())throw SecurityFault.invalid();var row=rows.get(0);
        // Recheck the actual HTTP bearer after acquiring session lock; a refresh
        // may have invalidated it between the filter and this service transaction.
        if(auth.getCredentials() instanceof PresentedBearer bearer && db.queryForObject(
                "select count(*) from cs_token where token_hash=? and session_id=? and kind='ACCESS' and used=false and expires_at>?",
                Integer.class,bearer.hash(),identity.sessionId(),System.currentTimeMillis())!=1)throw SecurityFault.invalid();
        var memberships=db.queryForList("select m.role_name from cs_membership m join cs_entity e on e.id=m.entity_id where m.account_id=? and m.entity_id=? and m.active=true and e.active=true",identity.accountId(),row.get("entity_id"));
        if(memberships.isEmpty())throw SecurityFault.invalid();row.put("role_name",memberships.get(0).get("role_name"));
        return new Identity((String)row.get("account_id"),(String)row.get("entity_id"),identity.sessionId(),(String)row.get("role_name"),((Number)row.get("stepup_until")).longValue());
    }
    public void role(Identity identity,String... roles){if(!Set.of(roles).contains(identity.role()))throw SecurityFault.denied();}
    public void strong(Identity identity){if(identity.stepupUntil()<=System.currentTimeMillis())throw new SecurityFault(403,"Se requiere verificación TOTP reciente");}
}
