package pe.edu.utp.microcreditos.credistock;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;
@Component
public class KeyRing {
    private final Map<String, byte[]> keys = new TreeMap<>();
    private final Properties config = new Properties();
    public KeyRing(Environment env) {
        String file = env.getProperty("credistock.keys.file", "");
        if (file.isBlank()) {
            if (!env.acceptsProfiles(Profiles.of("demo", "test")) || env.acceptsProfiles(Profiles.of("test-postgres"))
                    || !env.getProperty("spring.datasource.url", "").startsWith("jdbc:h2:mem:"))
                throw new IllegalStateException("Configure CREDISTOCK_KEYS_FILE con claves externas para la base persistente");
            for (String purpose : List.of("enc", "index", "audit", "otp")) {
                config.setProperty("active." + purpose, "demo1");
                keys.put(purpose + ".demo1", CryptoSupport.random(32));
            }
        } else {
            try (InputStream in = Files.newInputStream(Path.of(file))) { config.load(in); }
            catch (IOException e) { throw new IllegalStateException("No se pudo cargar el archivo externo de claves"); }
            for (String name : config.stringPropertyNames()) if (name.startsWith("key.")) {
                String id = name.substring(4);
                if (!id.matches("(enc|index|audit|otp)\\.[A-Za-z0-9_-]{1,40}")) throw new IllegalStateException("Identificador de clave inválido");
                try { byte[] key = Base64.getDecoder().decode(config.getProperty(name));
                    if (key.length != 32) throw new IllegalArgumentException(); keys.put(id, key);
                } catch (IllegalArgumentException ex) { throw new IllegalStateException("Las claves deben tener 256 bits en Base64"); }
            }
            for (String purpose : List.of("enc", "index", "audit")) key(purpose, active(purpose));
            // Transitional compatibility while the OTP store is not publicly wired.
            if (config.containsKey("active.otp") || !versions("otp").isEmpty())
                key("otp", active("otp"));
        }
        Set<String> fingerprints = new HashSet<>();
        for (byte[] key : keys.values()) if (!fingerprints.add(Base64.getEncoder().encodeToString(key)))
            throw new IllegalStateException("No reutilice material de clave entre finalidades o versiones");
    }
    public String active(String purpose) {
        String id = config.getProperty("active." + purpose);
        if (id == null || !id.matches("[A-Za-z0-9_-]{1,40}")) throw new IllegalStateException("Falta versión activa de clave");
        return id;
    }
    public byte[] key(String purpose, String id) {
        byte[] key = keys.get(purpose + "." + id);
        if (key == null) throw new SecurityFault(503, "Versión criptográfica no disponible");
        return key.clone();
    }
    public Set<String> versions(String purpose) {
        Set<String> result = new TreeSet<>();
        keys.keySet().stream().filter(k -> k.startsWith(purpose + ".")).forEach(k -> result.add(k.substring(purpose.length()+1)));
        return Set.copyOf(result);
    }
}
