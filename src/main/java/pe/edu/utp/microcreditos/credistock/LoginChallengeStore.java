package pe.edu.utp.microcreditos.credistock;

import java.util.Map;
import java.util.function.LongSupplier;
import java.util.function.LongPredicate;
import java.util.function.BiPredicate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Internal challenge lifecycle only. No external delivery, token issuance or public route. */
@Service
public class LoginChallengeStore {
    static final long TTL_MS = 300_000L;
    private final JdbcTemplate db;
    private final KeyRing keys;

    public LoginChallengeStore(JdbcTemplate db, KeyRing keys) {
        this.db = db;
        this.keys = keys;
    }

    record Issued(String id, String code, long expiresAt, boolean mfaRequired) {
        Issued(String id,String code,long expiresAt){this(id,code,expiresAt,false);}
        @Override public String toString() { return "Issued[redacted]"; }
    }

    private static void requireTransaction() {
        if (!TransactionSynchronizationManager.isActualTransactionActive())
            throw new IllegalStateException("Challenge operation requires transaction");
    }

    // Lock order: account -> target membership -> target entity -> challenge.
    // P3-E must coordinate future membership additions and entity mutations.
    // Historical email-only admission rejects MFA; composed admission binds it cryptographically.
    private record LockedContext(Map<String,Object> account, Map<String,Object> membership,
                                 Map<String,Object> entity) {}
    private LockedContext lockContext(String accountId,String entityId) {
        requireTransaction();
        var accounts=db.queryForList("select active,locked_until,mfa_enabled from cs_account where id=? for update",accountId);
        if(accounts.size()!=1)return null;
        var memberships=db.queryForList("select active,role_name from cs_membership where account_id=? and entity_id=? for update",accountId,entityId);
        if(memberships.size()!=1)return null;
        var entities=db.queryForList("select active from cs_entity where id=? for update",entityId);
        if(entities.size()!=1)return null;
        return new LockedContext(accounts.getFirst(),memberships.getFirst(),entities.getFirst());
    }
    private boolean mfa(LockedContext context){return Boolean.TRUE.equals(context.account().get("mfa_enabled"));}
    private String eligibleRole(LockedContext context,String accountId,long now) {
        return eligibleRole(context,accountId,now,false);
    }
    private String eligibleRole(LockedContext context,String accountId,long now,boolean allowMfa) {
        if(context==null || !Boolean.TRUE.equals(context.account().get("active"))
                || ((Number)context.account().get("locked_until")).longValue()>now
                || (!allowMfa && mfa(context))
                || !Boolean.TRUE.equals(context.membership().get("active"))
                || !Boolean.TRUE.equals(context.entity().get("active")))return null;
        Integer eligible=db.queryForObject("select count(*) from cs_membership m join cs_entity e on e.id=m.entity_id where m.account_id=? and m.active=true and e.active=true",Integer.class,accountId);
        return eligible!=null && eligible==1 ? (String)context.membership().get("role_name"):null;
    }
    private String lockEligibleRole(String accountId,String entityId,long now) {
        return eligibleRole(lockContext(accountId,entityId),accountId,now);
    }

    // Historical isolated primitive, retained for C2/C3A/B regression.
    // Never call from public authentication; it does not charge admission budgets.
    @Transactional
    Issued createPending(String accountId,String entityId,long now) {
        validateContext(accountId,entityId,now);
        var context=lockContext(accountId,entityId);
        String role=eligibleRole(context,accountId,now);
        if(role==null)throw SecurityFault.invalid();
        return issueLocked(accountId,entityId,role,now,false,false);
    }

    // Only the admission coordinator can supply the budget callback. Its
    // singleton gate must already be locked, before acquiring account locks.
    @Transactional(propagation=Propagation.MANDATORY)
    Issued createAdmitted(String accountId,String entityId,LongSupplier clock,LongPredicate budget) {
        return createAdmitted(accountId,entityId,clock,budget,false);
    }

    @Transactional(propagation=Propagation.MANDATORY)
    Issued createAdmitted(String accountId,String entityId,LongSupplier clock,LongPredicate budget,boolean allowMfa) {
        if(!validContext(accountId,entityId))return null;
        var context=lockContext(accountId,entityId);
        if(context==null)return null;
        long now=clock.getAsLong();
        validateContext(accountId,entityId,now);
        String role=eligibleRole(context,accountId,now,allowMfa);
        if(role==null || !budget.test(now))return null;
        return issueLocked(accountId,entityId,role,now,true,mfa(context));
    }

    private boolean validContext(String accountId,String entityId) {
        return accountId!=null && !accountId.isBlank() && accountId.length()<=36
                && entityId!=null && !entityId.isBlank() && entityId.length()<=36;
    }
    private void validateContext(String accountId,String entityId,long now) {
        if(!validContext(accountId,entityId) || now<0 || now>Long.MAX_VALUE-TTL_MS)
            throw new SecurityFault(400,"Contexto de desafío inválido");
        if(keys.versions("otp").isEmpty())throw new SecurityFault(503,"Clave OTP no disponible");
    }

    private Issued issueLocked(String accountId,String entityId,String role,long now,boolean managed,boolean mfaRequired) {
        // Account lock serializes every cooperating issuance. Fail closed if
        // its clock would move backwards relative to an existing live row.
        if(db.queryForObject("select count(*) from cs_login_challenge where account_id=? and purpose=? and status in ('PENDING_DELIVERY','READY') and created_at>?",
                Integer.class,accountId,LoginOtpProof.PURPOSE,now)!=0)
            throw new IllegalStateException("Challenge issuance clock moved backwards");
        db.update("update cs_login_challenge set status=case when expires_at<=? then 'EXPIRED' else 'SUPERSEDED' end,terminal_at=? where account_id=? and purpose=? and status in ('PENDING_DELIVERY','READY')",
                now,now,accountId,LoginOtpProof.PURPOSE);
        var revisions=db.queryForList("select revision from cs_login_credential_revision where account_id=?",accountId);
        long revision;
        if(revisions.isEmpty()){
            db.update("insert into cs_login_credential_revision(account_id,revision) values(?,1)",accountId);
            revision=1;
        }else revision=((Number)revisions.getFirst().get("revision")).longValue();
        String version=keys.active("otp"),id=CryptoSupport.token(),code=LoginOtpProof.generate();
        String mac=mfaRequired?LoginOtpProof.digestBoundMfa(keys,version,id,accountId,entityId,revision,role,code):LoginOtpProof.digestBound(keys,version,id,accountId,entityId,revision,role,code);
        if(db.update("insert into cs_login_challenge(id,account_id,entity_id,purpose,status,key_version,otp_mac,created_at,expires_at,attempts,credential_revision,role_at_issue,admission_managed) values(?,?,?,?,?,?,?,?,?,0,?,?,?)",
                id,accountId,entityId,LoginOtpProof.PURPOSE,"PENDING_DELIVERY",version,mac,now,now+TTL_MS,revision,role,managed)!=1)
            throw new IllegalStateException("No se pudo persistir el desafío");
        return new Issued(id,code,now+TTL_MS,mfaRequired);
    }

    enum Outcome {
        REJECTED, READY, DELIVERY_FAILED, WRONG_CODE, EXHAUSTED, CONSUMED, EXPIRED, SUPERSEDED
    }

    private record LockedChallenge(String id, Map<String,Object> row, LockedContext context,
                                   String account, long now) {
        String status(){return (String)row.get("status");}
        int attempts(){return ((Number)row.get("attempts")).intValue();}
        long created(){return ((Number)row.get("created_at")).longValue();}
        long expires(){return ((Number)row.get("expires_at")).longValue();}
        boolean live(){return "PENDING_DELIVERY".equals(status()) || "READY".equals(status());}
    }

    private static boolean validId(String id){return id!=null && id.matches("[A-Za-z0-9_-]{43}");}
    private static boolean validCode(String code){return code!=null && code.matches("[0-9]{6}");}

    // The first lookup locates the lock owner only. All authorization uses
    // rows re-read under locks. Sample the trusted server clock AFTER locks.
    private LockedChallenge lockChallenge(String id,LongSupplier clock) {
        requireTransaction();
        if(!validId(id))return null;
        var found=db.queryForList("select account_id,entity_id from cs_login_challenge where id=?",id);
        if(found.size()!=1)return null;
        String account=(String)found.getFirst().get("account_id"),entity=(String)found.getFirst().get("entity_id");
        var context=lockContext(account,entity);
        if(context==null)return null;
        var rows=db.queryForList("select * from cs_login_challenge where id=? for update",id);
        if(rows.size()!=1)return null;
        var row=rows.getFirst();
        if(!account.equals(row.get("account_id")) || !entity.equals(row.get("entity_id"))
                || !LoginOtpProof.PURPOSE.equals(row.get("purpose")))return null;
        long now=clock.getAsLong();
        if(now<0)throw new IllegalStateException("Invalid internal clock");
        return new LockedChallenge(id,row,context,account,now);
    }

    private boolean boundContextCurrent(LockedChallenge c) {
        String role=eligibleRole(c.context(),c.account(),c.now(),Boolean.TRUE.equals(c.row().get("admission_managed")));
        if(role==null || !role.equals(c.row().get("role_at_issue")) || c.row().get("credential_revision")==null)
            return false;
        var revisions=db.queryForList("select revision from cs_login_credential_revision where account_id=?",c.account());
        return revisions.size()==1 && ((Number)revisions.getFirst().get("revision")).longValue()
                ==((Number)c.row().get("credential_revision")).longValue();
    }

    /** Read-only C3-A precondition; not authorization or proof of delivery. */
    @Transactional(propagation=Propagation.MANDATORY)
    boolean isCurrent(String id,long now) {
        if(now<0)return false;
        var c=lockChallenge(id,()->now);
        return c!=null && c.live() && c.now()>=c.created() && c.now()<c.expires() && boundContextCurrent(c);
    }

    private Outcome transition(LockedChallenge c,String state,int attempts,boolean terminal,Outcome result) {
        Long terminalAt=terminal?c.now():null;
        int changed=db.update("update cs_login_challenge set status=?,attempts=?,terminal_at=? where id=? and status=? and attempts=?",
                state,attempts,terminalAt,c.id(),c.status(),c.attempts());
        if(changed!=1)throw new IllegalStateException("Locked challenge transition mismatch");
        return result;
    }

    // Expected rejections are values, not exceptions: the transaction commits
    // eligible wrong attempts. Unexpected failures propagate and roll back.
    private Outcome rejectOrTerminalize(LockedChallenge c) {
        if(c==null || !c.live() || c.now()<c.created())return Outcome.REJECTED;
        if(c.now()>=c.expires())return transition(c,"EXPIRED",c.attempts(),true,Outcome.EXPIRED);
        if(!boundContextCurrent(c))return transition(c,"SUPERSEDED",c.attempts(),true,Outcome.SUPERSEDED);
        return null;
    }

    // Internal only. The actual delivery provider and its acceptance semantics
    // arrive in C4. No caller may treat an email as verified by marking READY.
    @Transactional
    Outcome completeDelivery(String id,boolean accepted,LongSupplier clock) {
        var c=lockChallenge(id,clock);
        var rejection=rejectOrTerminalize(c);
        if(rejection!=null)return rejection;
        if(!"PENDING_DELIVERY".equals(c.status()))return Outcome.REJECTED;
        return accepted?transition(c,"READY",0,false,Outcome.READY)
                :transition(c,"DELIVERY_FAILED",0,true,Outcome.DELIVERY_FAILED);
    }

    // Internal replacement primitive. C3-C must admit and rate-limit resend
    // in the same transaction as replacement and new issuance.
    @Transactional
    Outcome supersede(String id,LongSupplier clock) {
        var c=lockChallenge(id,clock);
        var rejection=rejectOrTerminalize(c);
        if(rejection!=null)return rejection;
        return transition(c,"SUPERSEDED",c.attempts(),true,Outcome.SUPERSEDED);
    }

    /**
     * Internal consume primitive only; CONSUMED is not a session or a token.
     * C3-C must call this inside its encompassing transaction, then issue
     * session/tokens/audit in that SAME transaction before returning.
     */
    @Transactional
    Outcome verifyAndConsume(String id,String code,LongSupplier clock) {
        return verifyAndConsume(id,code,clock,null);
    }

    @Transactional
    Outcome verifyAndConsume(String id,String code,LongSupplier clock,BiPredicate<String,Long> secondFactor) {
        if(!validId(id) || !validCode(code))return Outcome.REJECTED;
        var c=lockChallenge(id,clock);
        var rejection=rejectOrTerminalize(c);
        if(rejection!=null)return rejection;
        if(!"READY".equals(c.status()))return Outcome.REJECTED;
        if(c.attempts()<0 || c.attempts()>=3)throw new IllegalStateException("Invalid READY attempt count");
        int attempt=c.attempts()+1;
        // Correct bound email proof AND required TOTP share one attempt and transaction.
        boolean required=mfa(c.context());
        if(proofMatches(c.row(),id,code,required) && (!required || secondFactor!=null && secondFactor.test(c.account(),c.now())))
            return transition(c,"CONSUMED",attempt,true,Outcome.CONSUMED);
        if(attempt==3)return transition(c,"EXHAUSTED",attempt,true,Outcome.EXHAUSTED);
        return transition(c,"READY",attempt,false,Outcome.WRONG_CODE);
    }

    // Cryptographic equality only. No eligibility, expiry, state or consumption.
    boolean matchesProof(String id,String code) {
        if(id==null || !id.matches("[A-Za-z0-9_-]{43}") || code==null || !code.matches("[0-9]{6}"))return false;
        var rows=db.queryForList("select c.account_id,c.entity_id,c.purpose,c.key_version,c.otp_mac,c.credential_revision,c.role_at_issue,a.mfa_enabled from cs_login_challenge c join cs_account a on a.id=c.account_id where c.id=?",id);
        if(rows.size()!=1)return false;
        return proofMatches(rows.getFirst(),id,code,Boolean.TRUE.equals(rows.getFirst().get("mfa_enabled")));
    }

    private boolean proofMatches(Map<String,Object> row,String id,String code,boolean required) {
        if(!LoginOtpProof.PURPOSE.equals(row.get("purpose")) || row.get("credential_revision")==null
                || row.get("role_at_issue")==null)return false;
        String version=(String)row.get("key_version"),account=(String)row.get("account_id"),
            entity=(String)row.get("entity_id"),role=(String)row.get("role_at_issue");
        long revision=((Number)row.get("credential_revision")).longValue();
        String expected=required?LoginOtpProof.digestBoundMfa(keys,version,id,account,entity,revision,role,code)
            :LoginOtpProof.digestBound(keys,version,id,account,entity,revision,role,code);
        return CryptoSupport.equal((String)row.get("otp_mac"),expected);
    }
}
