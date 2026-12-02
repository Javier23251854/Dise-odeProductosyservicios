package pe.edu.utp.microcreditos.credistock.identity;

import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.*;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

@Service
public class IdentityService {
    private final CommercialSupport s;

    public IdentityService(CommercialSupport s) {
        this.s = s;
    }

    // Preserve the binding of verification ID and evidence digest without relaxing AuditTrail.
    // The HMAC chain signs this 64-character, domain-separated identifier.
    static String anchor(String id, String hash) {
        return CryptoSupport.hash("identity-verification-v1:" + id + ":" + hash);
    }

    private void requireTarget(Identity actor, String accountId) {
        s.one("select m.account_id from cs_membership m join cs_account a on a.id=m.account_id"
            + " where m.account_id=? and m.entity_id=? and m.active=true and a.active=true",
            accountId, actor.entityId());
    }

    @Transactional
    public Map<String, Object> registerVerification(IdentityRequests.ProviderWebhook q) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA");
        requireTarget(i, q.accountId());

        String evidenceJson = s.encode(q.evidence());
        String verifHash = CryptoSupport.hash(evidenceJson);
        // The historical database uniqueness constraint is global for (account_id, provider_ref).
        // A reference already used in another entity must not expose that entity's record.
        var priors = s.db.queryForList(
            "select id, entity_id, status, verification_hash from cs_identity_verification where account_id=? and provider_ref=?",
            q.accountId(), q.providerRef());
        if (!priors.isEmpty()) {
            var prior = s.lower(priors.getFirst());
            require(i.entityId().equals(prior.get("entity_id"))
                && q.status().equals(prior.get("status"))
                && CryptoSupport.equal(verifHash, (String) prior.get("verification_hash")),
                "Referencia de verificación en conflicto");
            return Map.of("status", "ALREADY_PROCESSED", "verificationId", prior.get("id"));
        }

        String verifId = id();
        try {
            s.db.update("insert into cs_identity_verification (id, entity_id, account_id, provider, provider_ref, status, evidence_json, verification_hash, actor_id, created_at) values (?,?,?,?,?,?,?,?,?,?)",
                verifId, i.entityId(), q.accountId(), "THIRD_PARTY_KYC", q.providerRef(), q.status(),
                evidenceJson, verifHash, i.accountId(), System.currentTimeMillis());
        } catch (DuplicateKeyException conflict) {
            // Do not continue a PostgreSQL transaction after a unique violation.
            // Roll back and let a subsequent request resolve the committed reference.
            throw new SecurityFault(409, "Referencia de verificación en conflicto");
        }

        s.audit.append(i.entityId(), i.accountId(), "IDENTITY_VERIFIED", anchor(verifId, verifHash));
        return Map.of("status", "PROCESSED", "verificationId", verifId);
    }

    // AccessContext.current() deliberately locks account/session rows. Keep a normal
    // transaction so PostgreSQL allows those locks; the business query remains read-only.
    @Transactional
    public List<Map<String, Object>> getVerifications(String accountId) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA");
        requireTarget(i, accountId);
        return s.lower(s.db.queryForList(
            "select id, provider, provider_ref, status, created_at from cs_identity_verification where account_id=? and entity_id=? order by created_at desc",
            accountId, i.entityId()));
    }
}
