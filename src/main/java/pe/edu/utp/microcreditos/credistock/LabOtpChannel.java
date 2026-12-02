package pe.edu.utp.microcreditos.credistock;

import java.net.InetAddress;
import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Explicit simulated delivery only; never a real email or identity provider. */
@Component
public final class LabOtpChannel {
    public static final String LOGIN="LOGIN_EMAIL", REGISTRATION="REGISTRATION_EMAIL";
    private static final int CAPACITY=256;
    private record Entry(String code,long expiresAt) {
        @Override public String toString(){return "Entry[redacted]";}
    }
    private final Map<String,Entry> entries=new HashMap<>();
    private final JdbcTemplate db;
    private final boolean enabled;
    private final String executorToken;
    private final GmailOtpDelivery gmail;
    public LabOtpChannel(JdbcTemplate db,Environment env){
        this.db=db;
        gmail = GmailOtpDelivery.configure(env);
        var profiles=new HashSet<>(Arrays.asList(env.getActiveProfiles().length==0?env.getDefaultProfiles():env.getActiveProfiles()));
        boolean allowed=Set.of(Set.of("local"),Set.of("demo"),Set.of("h2"),Set.of("test"),Set.of("test-postgres"),Set.of("test","test-postgres")).contains(profiles);
        executorToken=env.getProperty("medudhai.lab.otp-executor-token","");
        boolean flag=env.getProperty("medudhai.lab.otp-enabled",Boolean.class,false);
        enabled=allowed && flag && env.getProperty("medudhai.lab.enabled",Boolean.class,false)
            && "simulated".equals(env.getProperty("app.integrations.mode")) && executorToken.matches("[A-Za-z0-9_-]{43}")
            && "none".equals(env.getProperty("server.forward-headers-strategy","none"));
        if(gmail != null && flag)throw new IllegalStateException("Choose exactly one OTP delivery channel");
        if(flag && !enabled)throw new IllegalStateException("Invalid simulated OTP channel configuration");
    }
    public boolean enabled(){return enabled || gmail != null;}
    public boolean emailDelivery(){return gmail != null;}
    public boolean deliver(String purpose,String id,String code,long expires,String destination){
        if(gmail == null)return accept(purpose,id,code,expires);
        if(TransactionSynchronizationManager.isActualTransactionActive())throw new IllegalStateException("OTP delivery must follow commit");
        key(purpose,id);
        return gmail.send(purpose,destination,code,expires);
    }
    public static InetAddress peer(String literal){
        // Servlet remote address, not X-Forwarded-For, DNS names or a request field.
        if(literal==null || literal.length()>45 || !literal.matches("[0-9A-Fa-f:.]+")
                || (!literal.contains(":") && !literal.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")))
            throw SecurityFault.invalid();
        try{
            if(literal.contains(":"))return InetAddress.getByName(literal);
            String[] fields=literal.split("\\.",-1);byte[] bytes=new byte[4];
            for(int i=0;i<4;i++){
                int n=Integer.parseInt(fields[i]);if(n>255)throw SecurityFault.invalid();
                bytes[i]=(byte)n;
            }
            return InetAddress.getByAddress(bytes);
        }
        catch(java.net.UnknownHostException ex){throw SecurityFault.invalid();}
    }
    private String key(String purpose,String id){
        if(!Set.of(LOGIN,REGISTRATION).contains(purpose) || id==null || !id.matches("[A-Za-z0-9_-]{36,43}"))
            throw SecurityFault.missing();
        return purpose+":"+id;
    }
    private boolean readable(String purpose,String id,long now){
        String sql=LOGIN.equals(purpose)
            ?"select count(*) from cs_login_challenge where id=? and purpose='LOGIN_EMAIL' and admission_managed=true and status='READY' and expires_at>?"
            :"select count(*) from cs_onboarding_session where id=? and otp_delivery_ready=true and otp_key_version is not null and status='PENDING_OTP' and consumed_at is null and otp_attempts<3 and expires_at>?";
        return db.queryForObject(sql,Integer.class,id,now)==1;
    }
    private boolean live(String purpose,String id,long now){
        String sql=LOGIN.equals(purpose)
            ?"select count(*) from cs_login_challenge where id=? and admission_managed=true and status in ('PENDING_DELIVERY','READY') and expires_at>?"
            :"select count(*) from cs_onboarding_session where id=? and status='PENDING_OTP' and consumed_at is null and otp_attempts<3 and otp_key_version is not null and expires_at>?";
        return db.queryForObject(sql,Integer.class,id,now)==1;
    }
    private void prune(long now){
        entries.entrySet().removeIf(e->e.getValue().expiresAt()<=now);
    }
    private void pruneTerminal(long now){
        entries.entrySet().removeIf(e->{
            String[] parts=e.getKey().split(":",2);
            return !live(parts[0],parts[1],now);
        });
    }
    public synchronized void discardIfTerminal(String purpose,String id){
        String k=key(purpose,id);
        if(entries.containsKey(k) && !live(purpose,id,System.currentTimeMillis()))entries.remove(k);
    }
    public synchronized boolean accept(String purpose,String id,String code,long expires){
        if(TransactionSynchronizationManager.isActualTransactionActive())
            throw new IllegalStateException("OTP delivery must follow commit");
        long now=System.currentTimeMillis();prune(now);
        if(enabled)pruneTerminal(now);
        if(!enabled || expires<=now || code==null || !code.matches("[0-9]{6}") || entries.size()>=CAPACITY)return false;
        String k=key(purpose,id);
        if(entries.containsKey(k))return false;
        entries.put(k,new Entry(code,expires));return true;
    }
    public synchronized void discard(String purpose,String id){entries.remove(key(purpose,id));}
    public synchronized String read(InetAddress peer,String token,String purpose,String id){
        if(!enabled || !peer.isLoopbackAddress() || !CryptoSupport.equal(executorToken,token))
            throw SecurityFault.missing();
        long now=System.currentTimeMillis();prune(now);
        String k=key(purpose,id);var e=entries.get(k);
        if(e==null || !readable(purpose,id,now)){entries.remove(k);throw SecurityFault.missing();}
        return e.code();
    }
}
