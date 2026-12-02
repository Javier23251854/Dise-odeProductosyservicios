package pe.edu.utp.microcreditos.credistock.identity;

import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import pe.edu.utp.microcreditos.credistock.SecurityFault;

/** Server-controlled public enrollment policy, not an authenticated membership grant. */
@Component
final class OnboardingEntityPolicy {
    private final JdbcTemplate db;
    private final Set<String> allowed;

    OnboardingEntityPolicy(JdbcTemplate db,
            @Value("${medudhai.onboarding.allowed-entities:}") String configured) {
        this.db = db;
        var parsed = new LinkedHashSet<String>();
        if (!configured.isBlank()) {
            for (String item : configured.split(",", -1)) {
                String id = item.strip();
                if (!validId(id) || !parsed.add(id))
                    throw new IllegalArgumentException("Configuración de entidades de registro inválida");
            }
        }
        allowed = Set.copyOf(parsed);
    }

    private static boolean validId(String id) {
        return id != null && id.matches("[A-Za-z0-9_-]{1,36}");
    }

    List<String> available() {
        return allowed.stream().sorted().filter(id -> db.queryForObject(
            "select count(*) from cs_entity where id=? and active=true", Integer.class, id) == 1).toList();
    }

    String select(String requested) {
        if (allowed.isEmpty()) throw new SecurityFault(503, "Registro comercial no disponible");
        String selected = requested;
        if (selected == null) {
            if (allowed.size() != 1)
                throw new SecurityFault(400, "Debe seleccionar una entidad de registro");
            selected = allowed.iterator().next();
        } else if (!validId(selected)) {
            throw new SecurityFault(400, "Entidad de registro inválida");
        }
        requireActive(selected, false);
        return selected;
    }

    void requireActive(String entity, boolean lock) {
        if (!allowed.contains(entity == null ? "" : entity))
            throw new SecurityFault(403, "Entidad no habilitada para registro");
        var rows = db.queryForList("select id from cs_entity where id=? and active=true"
            + (lock ? " for update" : ""), entity);
        if (rows.size() != 1)
            throw new SecurityFault(403, "Entidad no habilitada para registro");
    }
}
