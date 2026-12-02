package pe.edu.utp.microcreditos.credistock.identity;

import java.net.InetAddress;
import java.util.function.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import pe.edu.utp.microcreditos.credistock.LabOtpChannel;

/** Test-only adapter to the actual protected receiver; never reads OTP from DB/logs. */
final class LabOtpTestSupport {
    private LabOtpTestSupport(){}
    static String read(LabOtpChannel channel,String id){
        return channel.read(InetAddress.getLoopbackAddress(),System.getenv("MEDUDHAI_LAB_OTP_EXECUTOR_TOKEN"),LabOtpChannel.REGISTRATION,id);
    }
    static <T> T outside(PlatformTransactionManager manager,Supplier<T> work){
        var tx=new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_NOT_SUPPORTED);
        return tx.execute(st->work.get());
    }
    static void resetBudget(JdbcTemplate db){
        db.update("delete from cs_registration_otp_event");
        db.update("update cs_registration_otp_gate set last_seen=0 where singleton_id=1");
    }
    static void cleanupAccount(JdbcTemplate db,String email){
        for(var a:db.queryForList("select id,person_id from cs_account where username=?",email)){
            String account=(String)a.get("id");
            db.update("delete from cs_login_challenge where account_id=?",account);
            db.update("delete from cs_token where session_id in(select id from cs_session where account_id=?)",account);
            db.update("delete from cs_session where account_id=?",account);
            for(String commerce:db.queryForList("select id from cs_commerce where owner_account=?",String.class,account)){
                db.update("delete from cs_evidence where commerce_id=? and owner_account=?",commerce,account);
                db.update("delete from cs_commerce_profile where commerce_id=?",commerce);
                db.update("delete from cs_commerce where id=? and owner_account=?",commerce,account);
            }
            db.update("delete from cs_membership where account_id=?",account);
            db.update("delete from cs_account where id=?",account);
            db.update("delete from cs_person where id=?",a.get("person_id"));
        }
    }
}
