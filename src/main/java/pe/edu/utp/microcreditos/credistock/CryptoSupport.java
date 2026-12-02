package pe.edu.utp.microcreditos.credistock;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
public final class CryptoSupport {
    private static final SecureRandom RANDOM = new SecureRandom();
    private CryptoSupport() { }
    public static byte[] random(int count) { byte[] b = new byte[count]; RANDOM.nextBytes(b); return b; }
    public static String token() { return Base64.getUrlEncoder().withoutPadding().encodeToString(random(32)); }
    public static String hash(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (GeneralSecurityException e) { throw new IllegalStateException("SHA-256 no disponible", e); }
    }
    public static byte[] canonical(String... values) {
        try { var bytes = new ByteArrayOutputStream(); var out = new DataOutputStream(bytes);
            for (String value : values) { byte[] b = Objects.requireNonNull(value).getBytes(StandardCharsets.UTF_8); out.writeInt(b.length); out.write(b); }
            return bytes.toByteArray();
        } catch (IOException e) { throw new IllegalStateException(e); }
    }
    public static byte[] mac(byte[] key, byte[] data) {
        try { Mac mac = Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec(key,"HmacSHA256")); return mac.doFinal(data); }
        catch (GeneralSecurityException e) { throw new IllegalStateException("HMAC no disponible", e); }
    }
    public static boolean equal(String a, String b) {
        return a != null && b != null && MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
