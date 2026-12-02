package pe.edu.utp.microcreditos.credistock;

import java.net.InetAddress;
import java.util.HexFormat;
import java.util.Objects;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.function.BiPredicate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Internal admission only; NOT a public password authenticator or session issuer.
 * Caller must supply trusted server time and actual peer IP, not client headers.
 * Lock order: admission gate -> account -> membership -> entity -> challenge.
 * C3-C2 must acquire the gate before password authentication/account locking.
 */
@Service
class LoginAdmission {
    static final long IP_WINDOW=300_000L, ACCOUNT_WINDOW=900_000L, COOLDOWN=60_000L;
    static final int MAX_EVENTS=4096;
    private final JdbcTemplate db;
    private final LoginChallengeStore store;

    LoginAdmission(JdbcTemplate db,LoginChallengeStore store){this.db=db;this.store=store;}

    private void lockGate(){
        if(!TransactionSynchronizationManager.isActualTransactionActive())
            throw new IllegalStateException("Admission requires transaction");
        db.queryForObject("select singleton_id from cs_login_admission_gate where singleton_id=1 for update",Integer.class);
    }

    private long time(LongSupplier clock){
        long now=clock.getAsLong();
        long previous=db.queryForObject("select last_seen from cs_login_admission_gate where singleton_id=1",Long.class);
        if(now<0 || now>Long.MAX_VALUE-ACCOUNT_WINDOW || now<previous)
            throw new IllegalStateException("Admission clock invalid or regressed");
        if(db.update("update cs_login_admission_gate set last_seen=? where singleton_id=1",now)!=1)
            throw new IllegalStateException("Admission gate missing");
        db.update("delete from cs_login_rate_event where expires_at<=?",now);
        return now;
    }

    static String ipKey(InetAddress peer){
        return CryptoSupport.hash("ip-rate-v1:"+HexFormat.of().formatHex(Objects.requireNonNull(peer).getAddress()));
    }
    static String accountKey(String account){return CryptoSupport.hash("account-rate-v1:"+account);}

    private int count(String scope,String key){
        return db.queryForObject("select count(*) from cs_login_rate_event where scope_name=? and subject_key=?",Integer.class,scope,key);
    }
    private boolean charge(String scope,String key,long now,long window,int limit){
        if(count(scope,key)>=limit ||
                db.queryForObject("select count(*) from cs_login_rate_event",Integer.class)>=MAX_EVENTS)return false;
        if(db.update("insert into cs_login_rate_event(event_id,scope_name,subject_key,occurred_at,expires_at) values(?,?,?,?,?)",
                CryptoSupport.token(),scope,key,now,now+window)!=1)throw new IllegalStateException("Rate event insert mismatch");
        return true;
    }
    private boolean emit(String account,long now){
        String key=accountKey(account);
        if(db.queryForObject("select count(*) from cs_login_rate_event where scope_name='ACCOUNT_EMIT' and subject_key=? and occurred_at>?",
                Integer.class,key,now-COOLDOWN)>0)return false;
        return charge("ACCOUNT_EMIT",key,now,ACCOUNT_WINDOW,5);
    }

    /**
     * Caller supplies candidate account/entity only. C3-C2 must compose a
     * real password check inside this gate transaction before issuing.
     * A null result is a generic rejection. Every IP candidate consumes a
     * start slot unless its own budget or global capacity is already full.
     */
    @Transactional
    LoginChallengeStore.Issued start(InetAddress peer,String account,String entity,LongSupplier clock){
        lockGate();
        long now=time(clock);
        if(!charge("IP_START",ipKey(peer),now,IP_WINDOW,30))return null;
        return store.createAdmitted(account,entity,()->time(clock),t->emit(account,t));
    }

    record Candidate(String account,String entity,String destination) {}
    record StartResult(int status,LoginChallengeStore.Issued issued,String destination){
        @Override public String toString(){return "StartResult[status="+status+",redacted]";}
    }
    record VerifyResult(LoginChallengeStore.Outcome outcome,boolean limited) {}

    // Candidate supplier executes only AFTER charging the IP under the gate.
    // It must validate password, lock account and return its authoritative IDs.
    @Transactional
    StartResult startAuthenticated(InetAddress peer,Supplier<Candidate> authenticate,LongSupplier clock){
        return startAuthenticated(peer,authenticate,clock,false);
    }

    @Transactional
    StartResult startAuthenticated(InetAddress peer,Supplier<Candidate> authenticate,LongSupplier clock,boolean allowMfa){
        lockGate();
        long now=time(clock);
        if(!charge("IP_START",ipKey(peer),now,IP_WINDOW,30))return new StartResult(429,null,null);
        var candidate=authenticate.get();
        if(candidate==null)return new StartResult(401,null,null);
        boolean[] limited={false};
        var issued=store.createAdmitted(candidate.account(),candidate.entity(),()->time(clock),t->{
            boolean allowed=emit(candidate.account(),t);
            limited[0]=!allowed;
            return allowed;
        },allowMfa);
        return issued==null?new StartResult(limited[0]?429:401,null,null)
                :new StartResult(200,issued,candidate.destination());
    }

    /**
     * Every IP verification candidate is charged before parsing the ID.
     * Every known managed challenge ID charges its account, even malformed
     * codes, terminal replays or ineligible state; unknown IDs only charge IP.
     * Consumption remains internal; C3-C2 must issue session/tokens/audit in
     * the same encompassing transaction, only after CONSUMED.
     */
    @Transactional
    LoginChallengeStore.Outcome verify(InetAddress peer,String id,String code,LongSupplier clock){
        return verifyDetailed(peer,id,code,clock).outcome();
    }

    @Transactional
    VerifyResult verifyDetailed(InetAddress peer,String id,String code,LongSupplier clock){
        return verifyDetailed(peer,id,code,clock,null);
    }

    @Transactional
    VerifyResult verifyDetailed(InetAddress peer,String id,String code,LongSupplier clock,BiPredicate<String,Long> secondFactor){
        lockGate();
        long now=time(clock);
        if(!charge("IP_VERIFY",ipKey(peer),now,IP_WINDOW,60))return new VerifyResult(LoginChallengeStore.Outcome.REJECTED,true);
        if(id==null || !id.matches("[A-Za-z0-9_-]{43}"))return new VerifyResult(LoginChallengeStore.Outcome.REJECTED,false);
        var rows=db.queryForList("select account_id from cs_login_challenge where id=? and admission_managed=true and purpose=?",id,LoginOtpProof.PURPOSE);
        if(rows.size()!=1)return new VerifyResult(LoginChallengeStore.Outcome.REJECTED,false);
        String account=(String)rows.getFirst().get("account_id");
        if(db.queryForList("select id from cs_account where id=? for update",account).size()!=1)
            return new VerifyResult(LoginChallengeStore.Outcome.REJECTED,false);
        long candidateAt=time(clock);
        if(!charge("ACCOUNT_VERIFY",accountKey(account),candidateAt,ACCOUNT_WINDOW,10))
            return new VerifyResult(LoginChallengeStore.Outcome.REJECTED,true);
        return new VerifyResult(store.verifyAndConsume(id,code,()->time(clock),secondFactor),false);
    }
}
