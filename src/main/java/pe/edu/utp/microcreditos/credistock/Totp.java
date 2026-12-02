package pe.edu.utp.microcreditos.credistock;
import java.nio.ByteBuffer;
import java.security.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
public final class Totp {
    private Totp() { }
    public static String code(byte[] key,long step,int digits) {
        try { Mac mac=Mac.getInstance("HmacSHA1"); mac.init(new SecretKeySpec(key,"HmacSHA1"));
            byte[] bytes=mac.doFinal(ByteBuffer.allocate(8).putLong(step).array()); int offset=bytes[bytes.length-1]&15;
            int value=((bytes[offset]&127)<<24)|((bytes[offset+1]&255)<<16)|((bytes[offset+2]&255)<<8)|(bytes[offset+3]&255);
            int modulus=digits==8?100_000_000:1_000_000;
            return String.format(java.util.Locale.ROOT,"%0"+digits+"d",value%modulus);
        } catch(GeneralSecurityException ex){throw new IllegalStateException("TOTP no disponible",ex);}
    }
    public static long verify(byte[] key,String code,long now,long lastStep) {
        if(code==null || !code.matches("[0-9]{6}")) return -1;
        long current=now/30_000;
        for(long step=current-1;step<=current+1;step++)
            if(step>lastStep && CryptoSupport.equal(code(key,step,6),code)) return step;
        return -1;
    }
    public static String base32(byte[] bytes) {
        String alphabet="ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"; StringBuilder out=new StringBuilder();int buffer=0,bits=0;
        for(byte b:bytes){buffer=(buffer<<8)|(b&255);bits+=8;while(bits>=5){bits-=5;out.append(alphabet.charAt((buffer>>bits)&31));}}
        if(bits>0)out.append(alphabet.charAt((buffer<<(5-bits))&31));return out.toString();
    }
}
