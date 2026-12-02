package pe.edu.utp.microcreditos.credistock;

import java.util.*;
import javax.sql.DataSource;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class LoginChallengeStoreIntegrationTest {
    @Autowired LoginChallengeStore store;
    @Autowired AccountSessions sessions;
    @Autowired KeyRing keys;
    @Autowired @Qualifier("loginChallengeKeyGuardRunner") ApplicationRunner guard;
    @Autowired JdbcTemplate db;
    @Autowired DataSource source;
    @Autowired PlatformTransactionManager manager;
    String id;
    private static final String ENTITY="entidad-a";

    @BeforeEach void setup() throws Exception {
        try(var c=source.getConnection()) {
            System.out.println("P3-C2 effective test database engine: "+c.getMetaData().getDatabaseProductName());
        }
        id=UUID.randomUUID().toString();
        new TransactionTemplate(manager).executeWithoutResult(tx->{
            db.update("insert into cs_person values(?,true)",id);
            db.update("insert into cs_account(id,person_id,username,password_hash,active,mfa_enabled,mfa_last_step,failures,locked_until,recovery_expires) values(?,?,?,?,true,false,-1,0,0,0)",id,id,"c2-"+id,sessions.encode("Synthetic-C2-Password!"));
            db.update("insert into cs_membership values(?,?,'COMERCIO',true)",id,ENTITY);
        });
    }
    @AfterEach void cleanup() {
        if(id!=null) new TransactionTemplate(manager).executeWithoutResult(tx->{
            db.update("delete from cs_login_challenge where account_id=?",id);
            db.update("delete from cs_membership where account_id=?",id);
            db.update("delete from cs_account where id=?",id);
            db.update("delete from cs_person where id=?",id);
        });
    }
    private LoginChallengeStore.Issued issue() {return store.createPending(id,ENTITY,1_000_000L);}
    private Map<String,Object> row(String challenge) {
        return db.queryForMap("select * from cs_login_challenge where id=?",challenge);
    }
    private int count() {return db.queryForObject("select count(*) from cs_login_challenge where account_id=?",Integer.class,id);}

    @Test void persistedProofSurvivesStoreReconstructionWithoutSession() {
        var issued=issue();
        var stored=row(issued.id());
        assertEquals(43,issued.id().length());
        assertEquals("PENDING_DELIVERY",stored.get("status"));
        assertEquals("LOGIN_EMAIL",stored.get("purpose"));
        assertEquals(id,stored.get("account_id"));
        assertEquals(ENTITY,stored.get("entity_id"));
        assertEquals(keys.active("otp"),stored.get("key_version"));
        assertEquals(1_300_000L,((Number)stored.get("expires_at")).longValue());
        assertEquals(0,((Number)stored.get("attempts")).intValue());
        assertNull(stored.get("terminal_at"));
        assertTrue(((String)stored.get("otp_mac")).matches("[0-9a-f]{64}"));
        assertFalse(stored.containsValue(issued.code()));
        assertNotEquals(CryptoSupport.hash(issued.code()),stored.get("otp_mac"));
        assertEquals("Issued[redacted]",issued.toString());
        var reconstructed=new LoginChallengeStore(db,keys);
        assertTrue(reconstructed.matchesProof(issued.id(),issued.code()));
        String wrong=issued.code().equals("000000")?"000001":"000000";
        assertFalse(reconstructed.matchesProof(issued.id(),wrong));
        assertFalse(reconstructed.matchesProof(CryptoSupport.token(),issued.code()));
        assertFalse(reconstructed.matchesProof(issued.id(),"12345"));
        assertEquals(stored,row(issued.id()));
        assertEquals(0,db.queryForObject("select count(*) from cs_session where account_id=?",Integer.class,id));
        assertEquals(1,db.queryForObject("select count(*) from cs_key_usage where key_id=?",Integer.class,"otp."+keys.active("otp")));
    }
    @Test void independentChallengesHaveDifferentIdsAndProofs() {
        var a=issue();var b=issue();
        assertNotEquals(a.id(),b.id());
        assertNotEquals(row(a.id()).get("otp_mac"),row(b.id()).get("otp_mac"));
        assertEquals(2,count());
    }
    @Test void realConstraintsRejectInvalidMembershipStateAndAttempts() {
        assertEquals(401,assertThrows(SecurityFault.class,()->store.createPending(id,"entidad-b",1_000_000)).status());
        // Exercise the FK independently of the new service-level eligibility gate.
        assertThrows(DataIntegrityViolationException.class,()->db.update("insert into cs_login_challenge(id,account_id,entity_id,purpose,status,key_version,otp_mac,created_at,expires_at,attempts,credential_revision,role_at_issue) values(?,?,?,?,?,?,?,?,?,0,1,?)",CryptoSupport.token(),id,"entidad-b","LOGIN_EMAIL","PENDING_DELIVERY",keys.active("otp"),"0".repeat(64),1L,2L,"COMERCIO"));
        assertEquals(0,count());
        var issued=issue();
        for(String sql:List.of(
            "update cs_login_challenge set status='BOGUS' where id=?",
            "update cs_login_challenge set attempts=4 where id=?",
            "update cs_login_challenge set status='READY',attempts=3 where id=?",
            "update cs_login_challenge set status='CONSUMED' where id=?",
            "update cs_login_challenge set expires_at=created_at where id=?"))
            assertThrows(DataIntegrityViolationException.class,()->db.update(sql,issued.id()));
        assertEquals("PENDING_DELIVERY",row(issued.id()).get("status"));
        assertEquals(1,count());
    }
    @Test void outerTransactionRollbackLeavesNoChallenge() {
        assertThrows(IllegalStateException.class,()->new TransactionTemplate(manager).executeWithoutResult(tx->{
            issue();assertEquals(1,count());throw new IllegalStateException("synthetic rollback");
        }));
        assertEquals(0,count());
    }
    @Test void corruptOrUnknownProofKeyFailsClosed() {
        var a=issue();
        db.update("update cs_login_challenge set otp_mac=? where id=?","0".repeat(64),a.id());
        assertFalse(store.matchesProof(a.id(),a.code()));
        db.update("update cs_login_challenge set key_version='missing-c2' where id=?",a.id());
        assertEquals(503,assertThrows(SecurityFault.class,()->store.matchesProof(a.id(),a.code())).status());
    }

    @Test void keyGuardRejectsMissingVersionForLiveChallenge() throws Exception {
        long now=System.currentTimeMillis();
        var a=store.createPending(id,ENTITY,now);
        db.update("update cs_login_challenge set key_version='missing-c2' where id=?",a.id());
        assertEquals(503,assertThrows(SecurityFault.class,()->guard.run(null)).status());
        db.update("update cs_login_challenge set status='EXPIRED',terminal_at=? where id=?",now+300_000L,a.id());
        assertDoesNotThrow(()->guard.run(null));
    }
}
