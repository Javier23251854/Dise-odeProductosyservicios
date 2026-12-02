package pe.edu.utp.microcreditos.credistock;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;

/** Internal proof primitive, not an authentication or delivery service. */
final class LoginOtpProof {
    static final String PURPOSE = "LOGIN_EMAIL";
    private static final SecureRandom RANDOM = new SecureRandom();
    private LoginOtpProof() {}

    static String generate() {
        return String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
    }

    static String digest(KeyRing keys, String version, String id, String account,
                         String entity, String code) {
        if (code == null || !code.matches("[0-9]{6}"))
            throw new SecurityFault(400, "Formato OTP inválido");
        if (id == null || !id.matches("[A-Za-z0-9_-]{43}") || account == null || entity == null)
            throw new SecurityFault(400, "Contexto de desafío inválido");
        return HexFormat.of().formatHex(CryptoSupport.mac(keys.key("otp", version),
            CryptoSupport.canonical("MeduDHAI", "otp-proof-v1", PURPOSE, version, id, account, entity, code)));
    }

    // The MFA domain cannot be verified as an email-only proof.
    static String digestBoundMfa(KeyRing keys,String version,String id,String account,
                                 String entity,long revision,String role,String code) {
        String bound=digestBound(keys,version,id,account,entity,revision,role,code);
        return HexFormat.of().formatHex(CryptoSupport.mac(keys.key("otp",version),
            CryptoSupport.canonical("MeduDHAI","otp-proof-mfa-v1",bound)));
    }

    static String digestBound(KeyRing keys, String version, String id, String account,
                              String entity, long revision, String role, String code) {
        if (code == null || !code.matches("[0-9]{6}") || id == null
                || !id.matches("[A-Za-z0-9_-]{43}") || account == null || entity == null
                || revision < 1 || role == null)
            throw new SecurityFault(400,"Contexto de desafío inválido");
        return HexFormat.of().formatHex(CryptoSupport.mac(keys.key("otp",version),
            CryptoSupport.canonical("MeduDHAI","otp-proof-v2",PURPOSE,version,id,account,entity,
                Long.toString(revision),role,code)));
    }
}
