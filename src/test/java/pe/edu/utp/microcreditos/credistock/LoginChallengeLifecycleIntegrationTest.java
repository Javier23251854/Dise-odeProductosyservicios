package pe.edu.utp.microcreditos.credistock;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static pe.edu.utp.microcreditos.credistock.LoginChallengeStore.Outcome.*;

/** Real independent JDBC transactions; no mocked persistence or public login. */
@SpringBootTest
class LoginChallengeLifecycleIntegrationTest {
    @Autowired JdbcTemplate db;
    @Autowired DataSource dataSource;
    @Autowired PlatformTransactionManager manager;
    @Autowired LoginChallengeStore store;
    @Autowired AccountSessions sessions;
    @Autowired KeyRing keys;
    String account,entity;
    long now;

    @BeforeEach void setup() throws Exception {
        try(var c=dataSource.getConnection()){
            System.out.println("P3-C3B effective test database engine: "+c.getMetaData().getDatabaseProductName());
        }
        now=System.currentTimeMillis();
        account=UUID.randomUUID().toString();entity=UUID.randomUUID().toString();
        new TransactionTemplate(manager).executeWithoutResult(tx->{
            db.update("insert into cs_entity values(?,?,true)",entity,"C3B synthetic");
            db.update("insert into cs_person values(?,true)",account);
            db.update("insert into cs_account(id,person_id,username,password_hash,active,mfa_enabled,mfa_last_step,failures,locked_until,recovery_expires) values(?,?,?,?,true,false,-1,0,0,0)",account,account,account,sessions.encode("Synthetic-C3B-Password!"));
            db.update("insert into cs_membership values(?,?,?,true)",account,entity,"COMERCIO");
        });
    }
    @AfterEach void cleanup(){
        if(account==null)return;
        new TransactionTemplate(manager).executeWithoutResult(tx->{
            db.update("delete from cs_login_challenge where account_id=?",account);
            db.update("delete from cs_token where session_id in (select id from cs_session where account_id=?)",account);
            db.update("delete from cs_session where account_id=?",account);
            db.update("delete from cs_membership where account_id=?",account);
            db.update("delete from cs_account where id=?",account);
            db.update("delete from cs_person where id=?",account);
            db.update("delete from cs_entity where id=?",entity);
        });
    }
    private LoginChallengeStore.Issued pending(){return store.createPending(account,entity,now);}
    private LoginChallengeStore.Issued ready(){
        var a=pending();assertEquals(READY,store.completeDelivery(a.id(),true,()->now));return a;
    }
    private Map<String,Object> row(String id){return db.queryForMap("select * from cs_login_challenge where id=?",id);}
    private String wrong(LoginChallengeStore.Issued a){return a.code().equals("000000")?"000001":"000000";}
    private LoginChallengeStore.Outcome verify(LoginChallengeStore.Issued a,String code){
        return store.verifyAndConsume(a.id(),code,()->now+1);
    }
    private void state(LoginChallengeStore.Issued a,String status,int attempts,Long terminal){
        var r=row(a.id());assertEquals(status,r.get("status"));
        assertEquals(attempts,((Number)r.get("attempts")).intValue());
        if(terminal==null)assertNull(r.get("terminal_at"));
        else assertEquals(terminal.longValue(),((Number)r.get("terminal_at")).longValue());
    }
    private void noSession(){
        assertEquals(0,db.queryForObject("select count(*) from cs_session where account_id=?",Integer.class,account));
        assertEquals(0,db.queryForObject("select count(*) from cs_token t join cs_session s on s.id=t.session_id where s.account_id=?",Integer.class,account));
    }
    private void await(CountDownLatch latch){
        try {if(!latch.await(15,TimeUnit.SECONDS))throw new AssertionError("Timed out waiting for test coordination");}
        catch(InterruptedException e){Thread.currentThread().interrupt();throw new AssertionError("Interrupted",e);}
    }
    private <T> List<T> race(int count,Supplier<T> action) throws Exception {
        var pool=Executors.newFixedThreadPool(count);
        var waiting=new CountDownLatch(count);var start=new CountDownLatch(1);
        var futures=new ArrayList<Future<T>>();
        try {
            for(int i=0;i<count;i++)futures.add(pool.submit(()->{waiting.countDown();await(start);return action.get();}));
            await(waiting);start.countDown();
            var out=new ArrayList<T>();
            for(var f:futures)out.add(f.get(30,TimeUnit.SECONDS));
            return out;
        } finally {
            start.countDown();pool.shutdownNow();
            assertTrue(pool.awaitTermination(30,TimeUnit.SECONDS),"Workers did not terminate");
        }
    }

    @Test void pendingCannotConsumeThenReadyConsumesExactlyOnceWithoutSession(){
        var a=pending();
        assertEquals(REJECTED,verify(a,a.code()));state(a,"PENDING_DELIVERY",0,null);
        assertEquals(READY,store.completeDelivery(a.id(),true,()->now));
        assertEquals(REJECTED,store.completeDelivery(a.id(),true,()->now+1));
        assertEquals(CONSUMED,verify(a,a.code()));state(a,"CONSUMED",1,now+1);
        var before=row(a.id());assertEquals(REJECTED,verify(a,a.code()));
        assertEquals(REJECTED,store.supersede(a.id(),()->now+2));
        assertEquals(REJECTED,store.completeDelivery(a.id(),false,()->now+2));
        assertEquals(before,row(a.id()));noSession();
    }

    @Test void twoIncorrectAttemptsCommitAndThirdCorrectConsumes(){
        var a=ready();
        assertEquals(WRONG_CODE,verify(a,wrong(a)));state(a,"READY",1,null);
        assertEquals(WRONG_CODE,verify(a,wrong(a)));state(a,"READY",2,null);
        assertEquals(CONSUMED,verify(a,a.code()));state(a,"CONSUMED",3,now+1);
        noSession();
    }

    @Test void thirdIncorrectAttemptExhaustsAndCorrectReplayCannotRevive(){
        var a=ready();
        assertEquals(WRONG_CODE,verify(a,wrong(a)));assertEquals(WRONG_CODE,verify(a,wrong(a)));
        assertEquals(EXHAUSTED,verify(a,wrong(a)));state(a,"EXHAUSTED",3,now+1);
        var before=row(a.id());assertEquals(REJECTED,verify(a,a.code()));
        assertEquals(REJECTED,store.completeDelivery(a.id(),true,()->now+2));
        assertEquals(before,row(a.id()));noSession();
    }

    @Test void exactExpiryRejectsReadyAndPendingWithoutChargingAttempts(){
        var a=ready();assertEquals(WRONG_CODE,verify(a,wrong(a)));
        assertEquals(EXPIRED,store.verifyAndConsume(a.id(),a.code(),a::expiresAt));
        state(a,"EXPIRED",1,a.expiresAt());
        assertEquals(REJECTED,store.verifyAndConsume(a.id(),a.code(),()->a.expiresAt()+1));
        var b=pending();
        assertEquals(EXPIRED,store.completeDelivery(b.id(),true,b::expiresAt));
        state(b,"EXPIRED",0,b.expiresAt());
        var c=ready();
        assertEquals(CONSUMED,store.verifyAndConsume(c.id(),c.code(),()->c.expiresAt()-1));
        state(c,"CONSUMED",1,c.expiresAt()-1);
    }

    @Test void deliveryFailureIsTerminalAndCannotBePromoted(){
        var a=pending();assertEquals(DELIVERY_FAILED,store.completeDelivery(a.id(),false,()->now+1));
        state(a,"DELIVERY_FAILED",0,now+1);
        assertEquals(REJECTED,store.completeDelivery(a.id(),true,()->now+2));
        assertEquals(REJECTED,verify(a,a.code()));
        assertEquals(REJECTED,store.supersede(a.id(),()->now+2));state(a,"DELIVERY_FAILED",0,now+1);
    }

    @Test void malformedUnknownAndBackwardTimeDoNotChargeOrMutate(){
        var a=ready();var before=row(a.id());
        for(String bad:Arrays.asList(null,"","12345","1234567","１２３４５６","12345a"))
            assertEquals(REJECTED,store.verifyAndConsume(a.id(),bad,()->{throw new AssertionError("Clock not needed");}));
        assertEquals(REJECTED,store.verifyAndConsume("bad",a.code(),()->{throw new AssertionError("Clock not needed");}));
        assertEquals(REJECTED,store.verifyAndConsume(CryptoSupport.token(),a.code(),()->now));
        assertEquals(REJECTED,store.verifyAndConsume(a.id(),a.code(),()->now-1));
        assertEquals(before,row(a.id()));noSession();
    }

    @Test void explicitReplacementTerminatesOldGenerationWithoutResettingHistory(){
        var a=ready();assertEquals(WRONG_CODE,verify(a,wrong(a)));
        assertEquals(SUPERSEDED,store.supersede(a.id(),()->now+1));state(a,"SUPERSEDED",1,now+1);
        var b=ready();assertNotEquals(a.id(),b.id());
        assertEquals(REJECTED,verify(a,a.code()));assertEquals(CONSUMED,verify(b,b.code()));
        state(a,"SUPERSEDED",1,now+1);state(b,"CONSUMED",1,now+1);
    }

    @Test void changedRoleOrRevisionTerminalizesOnNextOperation(){
        var a=ready();
        db.update("update cs_membership set role_name='ANALISTA' where account_id=? and entity_id=?",account,entity);
        assertEquals(SUPERSEDED,verify(a,a.code()));state(a,"SUPERSEDED",0,now+1);
        db.update("update cs_membership set role_name='COMERCIO' where account_id=? and entity_id=?",account,entity);
        assertEquals(REJECTED,verify(a,a.code()));
        var b=pending();db.update("update cs_login_credential_revision set revision=revision+1 where account_id=?",account);
        assertEquals(SUPERSEDED,store.completeDelivery(b.id(),true,()->now+1));state(b,"SUPERSEDED",0,now+1);
    }

    @Test void outerRollbackRevertsWrongAttemptConsumptionAndDelivery(){
        var a=pending();
        var tx=new TransactionTemplate(manager);
        assertThrows(IllegalStateException.class,()->tx.executeWithoutResult(st->{
            assertEquals(READY,store.completeDelivery(a.id(),true,()->now));
            throw new IllegalStateException("synthetic rollback");
        }));
        state(a,"PENDING_DELIVERY",0,null);
        assertEquals(READY,store.completeDelivery(a.id(),true,()->now));
        assertThrows(IllegalStateException.class,()->tx.executeWithoutResult(st->{
            assertEquals(WRONG_CODE,verify(a,wrong(a)));throw new IllegalStateException("synthetic rollback");
        }));
        state(a,"READY",0,null);
        assertThrows(IllegalStateException.class,()->tx.executeWithoutResult(st->{
            assertEquals(CONSUMED,verify(a,a.code()));throw new IllegalStateException("synthetic rollback");
        }));
        state(a,"READY",0,null);assertEquals(CONSUMED,verify(a,a.code()));noSession();
    }

    @Test void missingKeyIsUnexpectedFailureAndDoesNotSpendAttempt(){
        var a=ready();String version=(String)row(a.id()).get("key_version");
        db.update("update cs_login_challenge set key_version='missing-c3b' where id=?",a.id());
        assertEquals(503,assertThrows(SecurityFault.class,()->verify(a,a.code())).status());
        state(a,"READY",0,null);
        db.update("update cs_login_challenge set key_version=? where id=?",version,a.id());
        assertEquals(CONSUMED,verify(a,a.code()));
    }

    @Test void simultaneousCorrectVerificationsHaveOneCommittedWinner() throws Exception {
        var a=ready();
        var outcomes=race(2,()->verify(a,a.code()));
        assertEquals(1,Collections.frequency(outcomes,CONSUMED));assertEquals(1,Collections.frequency(outcomes,REJECTED));
        state(a,"CONSUMED",1,now+1);noSession();
        System.out.println("P3-C3B concurrent correct: one CONSUMED, one REJECTED");
    }

    @Test void simultaneousWrongVerificationsCannotOverspendThreeAttempts() throws Exception {
        var a=ready();String bad=wrong(a);
        var outcomes=race(4,()->verify(a,bad));
        assertEquals(2,Collections.frequency(outcomes,WRONG_CODE));assertEquals(1,Collections.frequency(outcomes,EXHAUSTED));
        assertEquals(1,Collections.frequency(outcomes,REJECTED));state(a,"EXHAUSTED",3,now+1);
        assertEquals(REJECTED,verify(a,a.code()));noSession();
        System.out.println("P3-C3B concurrent wrong: two WRONG_CODE, one EXHAUSTED, one REJECTED");
    }

    @Test void committedInvalidationWinsAgainstContendingVerification() throws Exception {
        var a=ready();var pool=Executors.newSingleThreadExecutor();
        var started=new CountDownLatch(1);
        try{
            var tx=new TransactionTemplate(manager);
            Future<LoginChallengeStore.Outcome> contender=tx.execute(st->{
                db.queryForMap("select id from cs_account where id=? for update",account);
                var f=pool.submit(()->{started.countDown();return verify(a,a.code());});
                await(started);
                db.update("update cs_account set password_hash=? where id=?",sessions.encode("Synthetic-C3B-New-Password!"),account);
                LoginChallengeInvalidation.accountChanged(db,account,now+1);
                return f;
            });
            assertNotNull(contender);assertEquals(REJECTED,contender.get(30,TimeUnit.SECONDS));
            state(a,"SUPERSEDED",0,now+1);noSession();
            System.out.println("P3-C3B invalidation first: contender REJECTED");
        }finally{pool.shutdownNow();assertTrue(pool.awaitTermination(30,TimeUnit.SECONDS));}
    }

    @Test void clockIsSampledAfterContendedAccountLock() throws Exception {
        var a=ready();var pool=Executors.newSingleThreadExecutor();
        var started=new CountDownLatch(1);var clockCalled=new CountDownLatch(1);
        var clock=new AtomicLong(a.expiresAt()-1);
        try {
            Future<LoginChallengeStore.Outcome> contender=new TransactionTemplate(manager).execute(st->{
                db.queryForMap("select id from cs_account where id=? for update",account);
                var f=pool.submit(()->{
                    started.countDown();
                    return store.verifyAndConsume(a.id(),a.code(),()->{clockCalled.countDown();return clock.get();});
                });
                await(started);
                try {assertFalse(clockCalled.await(200,TimeUnit.MILLISECONDS),"Clock called before lock release");}
                catch(InterruptedException e){Thread.currentThread().interrupt();throw new AssertionError(e);}
                clock.set(a.expiresAt());return f;
            });
            assertNotNull(contender);assertEquals(EXPIRED,contender.get(30,TimeUnit.SECONDS));
            assertEquals(0,clockCalled.getCount());state(a,"EXPIRED",0,a.expiresAt());
            System.out.println("P3-C3B contended clock: EXPIRED at boundary");
        }finally{pool.shutdownNow();assertTrue(pool.awaitTermination(30,TimeUnit.SECONDS));}
    }

    @Test void reconstructedStoreContinuesPersistentAttempts(){
        var a=ready();assertEquals(WRONG_CODE,verify(a,wrong(a)));
        var second=new LoginChallengeStore(db,keys);
        var tx=new TransactionTemplate(manager);
        assertEquals(WRONG_CODE,tx.execute(st->second.verifyAndConsume(a.id(),wrong(a),()->now+2)));
        assertEquals(CONSUMED,tx.execute(st->second.verifyAndConsume(a.id(),a.code(),()->now+3)));
        state(a,"CONSUMED",3,now+3);noSession();
    }

    @Test void competingDeliveryDecisionsCannotOverwriteTerminalOrReady() throws Exception {
        var a=pending();
        var pool=Executors.newFixedThreadPool(2);
        var waiting=new CountDownLatch(2);var start=new CountDownLatch(1);
        try {
            var yes=pool.submit(()->{waiting.countDown();await(start);return store.completeDelivery(a.id(),true,()->now+1);});
            var no=pool.submit(()->{waiting.countDown();await(start);return store.completeDelivery(a.id(),false,()->now+1);});
            await(waiting);start.countDown();
            var accepted=yes.get(30,TimeUnit.SECONDS);var failed=no.get(30,TimeUnit.SECONDS);
            if(accepted==READY){assertEquals(REJECTED,failed);state(a,"READY",0,null);}
            else {assertEquals(REJECTED,accepted);assertEquals(DELIVERY_FAILED,failed);state(a,"DELIVERY_FAILED",0,now+1);}
        }finally{start.countDown();pool.shutdownNow();assertTrue(pool.awaitTermination(30,TimeUnit.SECONDS));}
    }
}
