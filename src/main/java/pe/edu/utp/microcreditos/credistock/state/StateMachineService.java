package pe.edu.utp.microcreditos.credistock.state;

import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.*;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

/**
 * Implementa las 5 máquinas de estado especificadas en DICCIONARIO_ESTADOS.md (B02.04):
 * IDENTIDAD, DISPUTA, REINTEGRO, RESERVA y POLITICA.
 *
 * Invariante: las transiciones no se borran — se registran en cs_audit_event.
 * Un estado no puede retroceder; la máquina valida la transición antes de escribir.
 */
@Service
public class StateMachineService {

    private final CommercialSupport s;

    public StateMachineService(CommercialSupport s) { this.s = s; }

    // ── Helpers ────────────────────────────────────────────────────────────

    private void require(boolean cond, String msg) {
        if (!cond) throw new SecurityFault(422, msg);
    }

    private String current(String table, String idCol, String id, String entityId) {
        var rows = s.db.queryForList(
            "select status from " + table + " where " + idCol + "=? and entity_id=?", id, entityId);
        if (rows.isEmpty()) throw new SecurityFault(404, "Registro no encontrado: " + id);
        return (String) rows.getFirst().get("status");
    }

    // ── IDENTIDAD ──────────────────────────────────────────────────────────

    private static final Map<String, List<String>> IDENTIDAD_TRANS = Map.of(
        "PENDIENTE",                List.of("EN_REVISION"),
        "EN_REVISION",              List.of("OBSERVADA", "VERIFICADA"),
        "OBSERVADA",                List.of("REVERIFICACION_REQUERIDA", "EN_REVISION"),
        "REVERIFICACION_REQUERIDA", List.of("EN_REVISION"),
        "VERIFICADA",               List.of("REVERIFICACION_REQUERIDA")
    );

    @Transactional
    public Map<String, Object> transitionIdentidad(StateRequests.IdentidadTransition q) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA");
        String cur = current("cs_identity_verification", "id", q.verificationId(), i.entityId());
        require(IDENTIDAD_TRANS.getOrDefault(cur, List.of()).contains(q.newStatus()),
            "Transición inválida IDENTIDAD: " + cur + " → " + q.newStatus());
        s.db.update("update cs_identity_verification set status=? where id=? and entity_id=?",
            q.newStatus(), q.verificationId(), i.entityId());
        s.audit.append(i.entityId(), i.accountId(), "IDENTIDAD_TRANSICION", q.verificationId());
        return Map.of("verificationId", q.verificationId(), "from", cur, "to", q.newStatus());
    }

    // ── DISPUTA ────────────────────────────────────────────────────────────

    private static final Map<String, List<String>> DISPUTA_TRANS = Map.of(
        "ABIERTA",          List.of("EN_INVESTIGACION", "CERRADA"),
        "EN_INVESTIGACION", List.of("RESUELTA"),
        "RESUELTA",         List.of("CERRADA")
    );

    @Transactional
    public Map<String, Object> openDisputa(StateRequests.DisputaOpen q) {
        var i = s.access.current();
        String disputaId = id();
        s.db.update(
            "insert into cs_dispute (id,entity_id,ticket_id,account_id,status,actor_id,opened_at) values (?,?,?,?,?,?,?)",
            disputaId, i.entityId(), q.ticketId(), q.accountId(), "ABIERTA", i.accountId(), now());
        s.audit.append(i.entityId(), i.accountId(), "DISPUTA_ABIERTA", disputaId);
        return Map.of("disputeId", disputaId, "status", "ABIERTA");
    }

    @Transactional
    public Map<String, Object> transitionDisputa(StateRequests.DisputaTransition q) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA");
        String cur = current("cs_dispute", "id", q.disputeId(), i.entityId());
        require(DISPUTA_TRANS.getOrDefault(cur, List.of()).contains(q.newStatus()),
            "Transición inválida DISPUTA: " + cur + " → " + q.newStatus());
        Long resolvedAt = q.newStatus().equals("RESUELTA") || q.newStatus().equals("CERRADA") ? now() : null;
        s.db.update("update cs_dispute set status=?,resolution=?,resolved_at=? where id=? and entity_id=?",
            q.newStatus(), q.resolution(), resolvedAt, q.disputeId(), i.entityId());
        s.audit.append(i.entityId(), i.accountId(), "DISPUTA_TRANSICION", q.disputeId());
        return Map.of("disputeId", q.disputeId(), "from", cur, "to", q.newStatus());
    }

    // ── REINTEGRO ──────────────────────────────────────────────────────────

    private static final Map<String, List<String>> REINTEGRO_TRANS = Map.of(
        "SOLICITADO",          List.of("AUTORIZADO", "RECHAZADO"),
        "AUTORIZADO",          List.of("ENVIADO"),
        "ENVIADO",             List.of("CONFIRMADO", "RESULTADO_DESCONOCIDO"),
        "RESULTADO_DESCONOCIDO", List.of("CONFIRMADO", "RECHAZADO")
    );

    @Transactional
    public Map<String, Object> createReintegro(StateRequests.ReintegroCreate q) {
        var i = s.access.current();
        String reintegroId = id();
        s.db.update(
            "insert into cs_reintegro (id,entity_id,dispute_id,account_id,amount,status,actor_id,created_at,updated_at) values (?,?,?,?,?,?,?,?,?)",
            reintegroId, i.entityId(), q.disputeId(), q.accountId(), q.amount(),
            "SOLICITADO", i.accountId(), now(), now());
        s.audit.append(i.entityId(), i.accountId(), "REINTEGRO_SOLICITADO", reintegroId);
        return Map.of("reintegroId", reintegroId, "status", "SOLICITADO");
    }

    @Transactional
    public Map<String, Object> transitionReintegro(StateRequests.ReintegroTransition q) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA");
        String cur = current("cs_reintegro", "id", q.reintegroId(), i.entityId());
        require(REINTEGRO_TRANS.getOrDefault(cur, List.of()).contains(q.newStatus()),
            "Transición inválida REINTEGRO: " + cur + " → " + q.newStatus());
        s.db.update("update cs_reintegro set status=?,updated_at=? where id=? and entity_id=?",
            q.newStatus(), now(), q.reintegroId(), i.entityId());
        s.audit.append(i.entityId(), i.accountId(), "REINTEGRO_TRANSICION", q.reintegroId());
        return Map.of("reintegroId", q.reintegroId(), "from", cur, "to", q.newStatus());
    }

    // ── RESERVA ────────────────────────────────────────────────────────────

    @Transactional
    public Map<String, Object> createReserva(StateRequests.ReservaCreate q) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA");
        String reservaId = id();
        long expiresAt = now() + q.ttlSeconds() * 1000L;
        s.db.update(
            "insert into cs_reserva (id,entity_id,account_id,amount,status,expires_at,actor_id,created_at) values (?,?,?,?,?,?,?,?)",
            reservaId, i.entityId(), q.accountId(), q.amount(), "ACTIVA", expiresAt, i.accountId(), now());
        s.audit.append(i.entityId(), i.accountId(), "RESERVA_CREADA", reservaId);
        return Map.of("reservaId", reservaId, "status", "ACTIVA", "expiresAt", expiresAt);
    }

    @Transactional
    public Map<String, Object> consumeReserva(String reservaId) {
        return updateReserva(reservaId, "ACTIVA", "CONSUMIDA", "RESERVA_CONSUMIDA");
    }

    @Transactional
    public Map<String, Object> liberarReserva(String reservaId) {
        return updateReserva(reservaId, "ACTIVA", "LIBERADA", "RESERVA_LIBERADA");
    }

    private Map<String, Object> updateReserva(String id, String from, String to, String action) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA");
        String cur = current("cs_reserva", "id", id, i.entityId());
        require(cur.equals(from), "Transición inválida RESERVA: esperado " + from + " pero es " + cur);
        s.db.update("update cs_reserva set status=? where id=? and entity_id=?", to, id, i.entityId());
        s.audit.append(i.entityId(), i.accountId(), action, id);
        return Map.of("reservaId", id, "from", from, "to", to);
    }

    // ── POLITICA ───────────────────────────────────────────────────────────

    private static final Map<String, List<String>> POLITICA_TRANS = Map.of(
        "BORRADOR",    List.of("EN_REVISION", "RETIRADA"),
        "EN_REVISION", List.of("APROBADA", "BORRADOR"),
        "APROBADA",    List.of("RETIRADA")
    );

    @Transactional
    public Map<String, Object> createPolitica(StateRequests.PoliticaCreate q) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN");
        String polId = id();
        String polJson = s.encode(q.policy());
        String polHash = CryptoSupport.hash(polJson);
        s.db.update(
            "insert into cs_politica_version (id,entity_id,version_tag,status,policy_json,policy_hash,actor_id,created_at) values (?,?,?,?,?,?,?,?)",
            polId, i.entityId(), q.versionTag(), "BORRADOR", polJson, polHash, i.accountId(), now());
        s.audit.append(i.entityId(), i.accountId(), "POLITICA_CREADA", polId);
        return Map.of("politicaId", polId, "versionTag", q.versionTag(), "status", "BORRADOR");
    }

    @Transactional
    public Map<String, Object> transitionPolitica(StateRequests.PoliticaTransition q) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN");
        String cur = current("cs_politica_version", "id", q.politicaId(), i.entityId());
        require(POLITICA_TRANS.getOrDefault(cur, List.of()).contains(q.newStatus()),
            "Transición inválida POLITICA: " + cur + " → " + q.newStatus());
        Long approvedAt = q.newStatus().equals("APROBADA") ? now() : null;
        s.db.update("update cs_politica_version set status=?,approved_at=? where id=? and entity_id=?",
            q.newStatus(), approvedAt, q.politicaId(), i.entityId());
        s.audit.append(i.entityId(), i.accountId(), "POLITICA_TRANSICION", q.politicaId());
        return Map.of("politicaId", q.politicaId(), "from", cur, "to", q.newStatus());
    }
}
