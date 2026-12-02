package pe.edu.utp.microcreditos.credistock;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
public class FieldCipher {
    private final KeyRing keys; private final JdbcTemplate db;
    public FieldCipher(KeyRing keys, JdbcTemplate db) { this.keys=keys; this.db=db; }
    @Transactional
    public String encrypt(String tenant, String record, String field, String plaintext) {
        String id=keys.active("enc"); String scope="enc."+id;
        List<Long> usage=db.query("select used_count from cs_key_usage where key_id=? for update", (rs,n)->rs.getLong(1),scope);
        // Se inicializa cada versión al arrancar, antes de atender peticiones.
        if (usage.isEmpty() || usage.get(0)>=1_000_000) throw new SecurityFault(503,"Se requiere rotación de clave de escritura");
        byte[] nonce=CryptoSupport.random(12);
        String n=Base64.getUrlEncoder().withoutPadding().encodeToString(nonce);
        db.update("insert into cs_nonce(key_id,nonce) values(?,?)",scope,n);
        db.update("update cs_key_usage set used_count=used_count+1 where key_id=?",scope);
        try {
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(keys.key("enc",id),"AES"),new GCMParameterSpec(128,nonce));
            cipher.updateAAD(context(tenant,record,field,id));
            return "g1."+id+"."+n+"."+Base64.getUrlEncoder().withoutPadding().encodeToString(cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) { throw new SecurityFault(503,"No se pudo proteger el dato"); }
    }
    public String decrypt(String tenant, String record, String field, String envelope) {
        try {
            String[] parts=envelope.split("\\.",-1);
            if(parts.length!=4 || !parts[0].equals("g1")) throw new IllegalArgumentException();
            byte[] nonce=Base64.getUrlDecoder().decode(parts[2]);
            if(nonce.length!=12) throw new IllegalArgumentException();
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,new SecretKeySpec(keys.key("enc",parts[1]),"AES"),new GCMParameterSpec(128,nonce));
            cipher.updateAAD(context(tenant,record,field,parts[1]));
            return new String(cipher.doFinal(Base64.getUrlDecoder().decode(parts[3])),StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException ex) { throw new SecurityFault(409,"Integridad o contexto del dato no válido"); }
    }
    private byte[] context(String tenant,String record,String field,String keyId) {
        return CryptoSupport.canonical("CrediStock","field-v1",tenant,record,field,keyId);
    }
    public Map<String,String> identityIndexes(String tenant,String dni) {
        if(!dni.matches("[0-9]{8}")) throw new SecurityFault(400,"DNI sintético debe tener ocho dígitos");
        Map<String,String> result=new TreeMap<>();
        for(String id:keys.versions("index")) result.put(id,HexFormat.of().formatHex(CryptoSupport.mac(keys.key("index",id),CryptoSupport.canonical("identity-v1",tenant,"DNI",dni))));
        return result;
    }
}
