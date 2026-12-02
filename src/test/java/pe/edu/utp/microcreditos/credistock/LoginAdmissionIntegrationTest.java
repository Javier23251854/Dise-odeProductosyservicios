package pe.edu.utp.microcreditos.credistock;

import java.net.InetAddress;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.parallel.Isolated;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static pe.edu.utp.microcreditos.credistock.LoginChallengeStore.Outcome.*;

@SpringBootTest
@Isolated("Global admission gate and synthetic clock")
class LoginAdmissionIntegrationTest {
    @Autowired JdbcTemplate db;
    @Autowired DataSource source;
    @Autowired PlatformTransactionManager manager;
    @Autowired LoginAdmission admission;
    @Autowired LoginChallengeStore store;
    @Autowired AccountSessions sessions;
    String account,entity;
    long now;
    private InetAddress ip(int n){
        try{return InetAddress.getByAddress(new byte[]{(byte)192,0,2,(byte)n});}
        catch(java.net.UnknownHostException e){throw new AssertionError(e);}
    }

    @BeforeEach void setup() throws Exception{
        try(var c=source.getConnection()){
            System.out.println("P3-C3C1 effective test database engine: "+c.getMetaData().getDatabaseProductName());
        }
        now=System.currentTimeMillis();
        account=UUID.randomUUID().toString();entity=UUID.randomUUID().toString();
        new TransactionTemplate(manager).executeWithoutResult(tx->{
            assertEquals(0,total());
            db.update("update cs_login_admission_gate set last_seen=0 where singleton_id=1");
            db.update("insert into cs_entity values(?,?,true)",entity,"Synthetic C3C1");
            db.update("insert into cs_person values(?,true)",account);
            db.update("insert into cs_account(id,person_id,username,password_hash,active,mfa_enabled,mfa_last_step,failures,locked_until,recovery_expires) values(?,?,?,?,true,false,-1,0,0,0)",account,account,account,sessions.encode("Synthetic-C3C1-Password!"));
            db.update("insert into cs_membership values(?,?,?,true)",account,entity,"COMERCIO");
        });
    }
    @AfterEach void cleanup(){
        if(account==null)return;
        new TransactionTemplate(manager).executeWithoutResult(tx->{
            db.update("delete from cs_login_rate_event");
            db.update("update cs_login_admission_gate set last_seen=0 where singleton_id=1");
            db.update("delete from cs_login_challenge where account_id=?",account);
            db.update("delete from cs_membership where account_id=?",account);
            db.update("delete from cs_account where id=?",account);
            db.update("delete from cs_person where id=?",account);
            db.update("delete from cs_entity where id=?",entity);
        });
    }
    private int total(){return db.queryForObject("select count(*) from cs_login_rate_event",Integer.class);}
    private int count(String scope,String key){return db.queryForObject("select count(*) from cs_login_rate_event where scope_name=? and subject_key=?",Integer.class,scope,key);}
    private int accountCount(String scope){return count(scope,LoginAdmission.accountKey(account));}
    private int ipCount(String scope,int n){return count(scope,LoginAdmission.ipKey(ip(n)));}
    private LoginChallengeStore.Issued start(int n,long at){return admission.start(ip(n),account,entity,()->at);}
    private LoginChallengeStore.Issued ready(int n,long at){
        var a=start(n,at);assertNotNull(a);assertEquals(READY,store.completeDelivery(a.id(),true,()->at));return a;
    }
    private LoginChallengeStore.Outcome verify(int n,String id,String code,long at){return admission.verify(ip(n),id,code,()->at);}
    private Map<String,Object> row(String id){return db.queryForMap("select * from cs_login_challenge where id=?",id);}
    private String status(String id){return (String)row(id).get("status");}
    private int attempts(String id){return ((Number)row(id).get("attempts")).intValue();}
    private int live(){return db.queryForObject("select count(*) from cs_login_challenge where account_id=? and status in ('PENDING_DELIVERY','READY')",Integer.class,account);}
    private String wrong(LoginChallengeStore.Issued a){return a.code().equals("000000")?"000001":"000000";}
    private void await(CountDownLatch l){
        try{if(!l.await(15,TimeUnit.SECONDS))throw new AssertionError("Coordination timeout");}
        catch(InterruptedException e){Thread.currentThread().interrupt();throw new AssertionError(e);}
    }
    private <T> List<T> race(Supplier<T> a,Supplier<T> b) throws Exception{
        var pool=Executors.newFixedThreadPool(2);var waiting=new CountDownLatch(2);var go=new CountDownLatch(1);
        try{
            var f=pool.submit(()->{waiting.countDown();await(go);return a.get();});
            var g=pool.submit(()->{waiting.countDown();await(go);return b.get();});
            await(waiting);go.countDown();
            return Arrays.asList(f.get(30,TimeUnit.SECONDS),g.get(30,TimeUnit.SECONDS));
        }finally{go.countDown();pool.shutdownNow();assertTrue(pool.awaitTermination(30,TimeUnit.SECONDS));}
    }

    @Test void cooldownExactBoundaryAndReplacementAcrossPeers(){
        var a=ready(1,now);
        assertNull(start(2,now+59_999));assertEquals("READY",status(a.id()));
        assertEquals(1,accountCount("ACCOUNT_EMIT"));assertEquals(1,live());
        var b=start(2,now+60_000);assertNotNull(b);assertNotEquals(a.id(),b.id());
        assertEquals("SUPERSEDED",status(a.id()));assertEquals("PENDING_DELIVERY",status(b.id()));
        assertEquals(Boolean.TRUE,row(b.id()).get("admission_managed"));
        assertEquals(2,accountCount("ACCOUNT_EMIT"));assertEquals(1,live());
        assertEquals(REJECTED,verify(3,a.id(),a.code(),now+60_000));
    }

    @Test void fiveEmissionsPerRollingWindowAcrossPeers(){
        for(int n=0;n<5;n++)assertNotNull(start(n+1,now+n*60_000L));
        assertEquals(5,accountCount("ACCOUNT_EMIT"));
        assertNull(start(6,now+899_999));assertEquals(5,accountCount("ACCOUNT_EMIT"));
        assertNotNull(start(6,now+900_000));assertEquals(5,accountCount("ACCOUNT_EMIT"));assertEquals(1,live());
    }

    @Test void thirtyIpStartsIncludeUnknownCandidatesAndResetAtBoundary(){
        for(int n=0;n<30;n++)assertNull(admission.start(ip(1),null,null,()->now));
        assertEquals(30,ipCount("IP_START",1));assertNull(start(1,now+299_999));
        assertEquals(0,accountCount("ACCOUNT_EMIT"));
        assertNotNull(start(2,now+299_999));
        assertNull(admission.start(ip(1),null,null,()->now+300_000));
        assertEquals(1,ipCount("IP_START",1));
    }

    @Test void sixtyIpVerificationsIncludeMalformedAndUnknownIds(){
        var a=ready(1,now);
        for(int n=0;n<60;n++)assertEquals(REJECTED,verify(2,n%2==0?"bad":CryptoSupport.token(),"bad",now));
        assertEquals(60,ipCount("IP_VERIFY",2));assertEquals(0,accountCount("ACCOUNT_VERIFY"));
        assertEquals(REJECTED,verify(2,a.id(),a.code(),now+299_999));assertEquals("READY",status(a.id()));
        assertEquals(CONSUMED,verify(3,a.id(),a.code(),now+299_999));
        assertEquals(REJECTED,verify(2,"bad","bad",now+300_000));assertEquals(1,ipCount("IP_VERIFY",2));
    }

    @Test void aggregateTenVerificationsSurviveNewGenerationAndNewPeer(){
        var a=ready(1,now);
        for(int n=0;n<4;n++)assertEquals(REJECTED,verify(1,a.id(),"bad",now));
        for(int n=0;n<2;n++)assertEquals(WRONG_CODE,verify(2,a.id(),wrong(a),now));
        var b=ready(3,now+60_000);
        for(int n=0;n<4;n++)assertEquals(REJECTED,verify(4,b.id(),"bad",now+60_000));
        assertEquals(10,accountCount("ACCOUNT_VERIFY"));assertEquals(REJECTED,verify(5,b.id(),b.code(),now+60_001));
        assertEquals("READY",status(b.id()));assertEquals(0,attempts(b.id()));
        var c=ready(6,now+899_999);
        assertEquals(REJECTED,verify(7,c.id(),c.code(),now+899_999));
        assertEquals(CONSUMED,verify(7,c.id(),c.code(),now+900_000));
        assertEquals(5,accountCount("ACCOUNT_VERIFY"));assertEquals(1,attempts(c.id()));
    }

    @Test void unmanagedChallengeCannotEnterBudgetedVerification(){
        var a=store.createPending(account,entity,now);
        assertEquals(READY,store.completeDelivery(a.id(),true,()->now));
        assertEquals(REJECTED,verify(1,a.id(),a.code(),now));
        assertEquals(0,accountCount("ACCOUNT_VERIFY"));assertEquals(1,ipCount("IP_VERIFY",1));
        assertEquals("READY",status(a.id()));
        var b=start(1,now);assertNotNull(b);assertEquals("SUPERSEDED",status(a.id()));assertEquals(1,live());
    }

    @Test void reconstructionUsesExistingCountersAndCooldown(){
        var a=ready(1,now);
        assertEquals(WRONG_CODE,verify(1,a.id(),wrong(a),now));
        var rebuilt=new LoginAdmission(db,store);var tx=new TransactionTemplate(manager);
        assertNull(tx.execute(st->rebuilt.start(ip(2),account,entity,()->now+1)));
        assertEquals(WRONG_CODE,tx.execute(st->rebuilt.verify(ip(2),a.id(),wrong(a),()->now+2)));
        assertEquals(2,accountCount("ACCOUNT_VERIFY"));assertEquals(2,attempts(a.id()));
    }

    @Test void concurrentStartsAdmitExactlyOneGeneration() throws Exception{
        var outcomes=race(()->start(1,now),()->start(2,now));
        assertEquals(1,outcomes.stream().filter(Objects::nonNull).count());
        assertEquals(1,live());assertEquals(1,accountCount("ACCOUNT_EMIT"));
        assertEquals(1,ipCount("IP_START",1));assertEquals(1,ipCount("IP_START",2));
        System.out.println("P3-C3C1 concurrent starts: one admitted generation");
    }

    @Test void concurrentVerificationAtAggregateBoundaryCannotOverspend() throws Exception{
        var a=ready(1,now);
        for(int n=0;n<9;n++)assertEquals(REJECTED,verify(1,a.id(),"bad",now));
        var results=race(()->verify(2,a.id(),wrong(a),now),()->verify(3,a.id(),wrong(a),now));
        assertEquals(1,Collections.frequency(results,WRONG_CODE));assertEquals(1,Collections.frequency(results,REJECTED));
        assertEquals(10,accountCount("ACCOUNT_VERIFY"));assertEquals(1,attempts(a.id()));
        System.out.println("P3-C3C1 concurrent verify: aggregate ten enforced");
    }

    @Test void outerRollbackRestoresReplacementAndBudget(){
        var a=ready(1,now);int prior=total();
        assertThrows(IllegalStateException.class,()->new TransactionTemplate(manager).executeWithoutResult(tx->{
            assertNotNull(start(2,now+60_000));assertEquals("SUPERSEDED",status(a.id()));
            throw new IllegalStateException("Synthetic rollback");
        }));
        assertEquals(prior,total());assertEquals("READY",status(a.id()));assertEquals(1,live());
        assertNotNull(start(2,now+60_000));assertEquals("SUPERSEDED",status(a.id()));
    }

    @Test void outerRollbackRestoresConsumptionAndVerificationBudgets(){
        var a=ready(1,now);int prior=total();
        assertThrows(IllegalStateException.class,()->new TransactionTemplate(manager).executeWithoutResult(tx->{
            assertEquals(CONSUMED,verify(2,a.id(),a.code(),now));throw new IllegalStateException("Synthetic rollback");
        }));
        assertEquals(prior,total());assertEquals("READY",status(a.id()));assertEquals(0,attempts(a.id()));
        assertEquals(CONSUMED,verify(2,a.id(),a.code(),now));assertEquals(1,accountCount("ACCOUNT_VERIFY"));
        assertEquals(0,db.queryForObject("select count(*) from cs_session where account_id=?",Integer.class,account));
    }

    @Test void backwardsClockFailsClosedWithoutChangingBudget(){
        var a=ready(1,now);int prior=total();
        assertThrows(IllegalStateException.class,()->verify(2,a.id(),a.code(),now-1));
        assertEquals(prior,total());assertEquals("READY",status(a.id()));
        assertEquals(CONSUMED,verify(2,a.id(),a.code(),now));
    }

    @Test void boundedStorageRejectsAtCapacityAndPrunesExpiredEvents(){
        var batch=new ArrayList<Object[]>();
        for(int i=0;i<LoginAdmission.MAX_EVENTS;i++)batch.add(new Object[]{CryptoSupport.token(),CryptoSupport.hash("fixture-"+i),now,now+300_000});
        db.batchUpdate("insert into cs_login_rate_event(event_id,scope_name,subject_key,occurred_at,expires_at) values(?,'IP_START',?,?,?)",batch);
        assertEquals(LoginAdmission.MAX_EVENTS,total());
        assertNull(start(1,now+299_999));assertEquals(LoginAdmission.MAX_EVENTS,total());assertEquals(0,live());
        assertNotNull(start(1,now+300_000));assertEquals(2,total());assertEquals(1,live());
        System.out.println("P3-C3C1 storage capacity: bounded and pruned");
    }

    @Test void inactiveCandidateChargesIpButNotEmission(){
        db.update("update cs_account set active=false where id=?",account);
        assertNull(start(1,now));assertEquals(1,ipCount("IP_START",1));assertEquals(0,accountCount("ACCOUNT_EMIT"));
        db.update("update cs_account set active=true where id=?",account);
        assertNotNull(start(1,now));assertEquals(1,accountCount("ACCOUNT_EMIT"));
    }

    @Test void peerKeysCanonicalizeMappedIpv4AndSeparateIpv6() throws Exception{
        byte[] mapped=new byte[16];mapped[10]=(byte)255;mapped[11]=(byte)255;
        System.arraycopy(ip(1).getAddress(),0,mapped,12,4);
        assertEquals(LoginAdmission.ipKey(ip(1)),LoginAdmission.ipKey(InetAddress.getByAddress(mapped)));
        byte[] v6=new byte[16];v6[0]=0x20;v6[1]=0x01;v6[15]=1;
        assertNotEquals(LoginAdmission.ipKey(ip(1)),LoginAdmission.ipKey(InetAddress.getByAddress(v6)));
    }

    @Test void terminalReplayStillChargesAccountButNeverChallengeAgain(){
        var a=ready(1,now);assertEquals(CONSUMED,verify(2,a.id(),a.code(),now));
        assertEquals(REJECTED,verify(3,a.id(),a.code(),now));assertEquals(2,accountCount("ACCOUNT_VERIFY"));
        assertEquals("CONSUMED",status(a.id()));assertEquals(1,attempts(a.id()));
    }
}
