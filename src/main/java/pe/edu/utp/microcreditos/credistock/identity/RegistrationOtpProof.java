package pe.edu.utp.microcreditos.credistock.identity;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;
import pe.edu.utp.microcreditos.credistock.*;

final class RegistrationOtpProof {
    private static final SecureRandom RANDOM=new SecureRandom();
    private RegistrationOtpProof(){}
    static String generate(){return String.format(Locale.ROOT,"%06d",RANDOM.nextInt(1_000_000));}
    static String digest(KeyRing keys,String version,String id,String email,String entity,String code){
        if(code==null || !code.matches("[0-9]{6}"))throw new SecurityFault(400,"Formato OTP inválido");
        return HexFormat.of().formatHex(CryptoSupport.mac(keys.key("otp",version),
            CryptoSupport.canonical("MeduDHAI","otp-proof-v1","REGISTRATION_EMAIL",version,id,email,entity,code)));
    }
}
