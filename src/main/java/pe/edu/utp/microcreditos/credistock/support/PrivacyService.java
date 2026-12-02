package pe.edu.utp.microcreditos.credistock.support;

import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.utp.microcreditos.credistock.FieldCipher;
import pe.edu.utp.microcreditos.credistock.SecurityFault;
import pe.edu.utp.microcreditos.credistock.LoginChallengeInvalidation;
import pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport;
import static pe.edu.utp.microcreditos.credistock.commercial.CommercialSupport.*;

@Service
public class PrivacyService {
    private final CommercialSupport s;
    private final FieldCipher cipher;

    public PrivacyService(CommercialSupport s, FieldCipher cipher) { 
        this.s = s; 
        this.cipher = cipher;
    }

    @Transactional
    public Map<String, Object> executeErasureRequest(String targetAccountId) {
        var i = s.access.current();
        s.access.role(i, "ENTIDAD_ADMIN", "ANALISTA"); 
        
        // The account update below is global, not tenant-local. Do not let
        // a tenant erase a foreign or shared account. Lock target before mutation.
        var target = s.db.queryForList("select id from cs_account where id=? for update", targetAccountId);
        if (target.isEmpty()) throw SecurityFault.missing();
        var memberships = s.db.queryForList(
            "select entity_id,active from cs_membership where account_id=? order by entity_id for update", targetAccountId);
        if (memberships.stream().noneMatch(m -> i.entityId().equals(m.get("entity_id")) && Boolean.TRUE.equals(m.get("active"))))
            throw SecurityFault.missing();
        require(memberships.size()==1, "La anonimización de una cuenta compartida requiere revisión");

        // V7: owner is reached through the offer and commerce, never debtor_account.
        // Conservative retention until P3-F defines certified terminal-state policy.
        // Even cancelled/failed originated credits remain protected in this scope.
        var retainedCredits = s.db.queryForList(
            "select oc.id from cs_originated_credit oc "
            + "join cs_credit_offer o on o.id=oc.offer_id and o.entity_id=oc.entity_id "
            + "join cs_commerce c on c.id=o.commerce_id and c.entity_id=o.entity_id "
            + "where c.owner_account=?",
            targetAccountId);
        require(retainedCredits.isEmpty(), "No se puede anonimizar: existen créditos originados sujetos a retención");
        
        // 2. Anonymize evidence
        var evidences = s.db.queryForList("select id from cs_evidence where owner_account=? and entity_id=?", targetAccountId, i.entityId());
        int updatedEvidence = 0;
        for (var ev : evidences) {
            String evId = (String) ev.get("id");
            String enc = cipher.encrypt(i.entityId(), evId, "anonymized", "ANONYMIZED");
            updatedEvidence += s.db.update("update cs_evidence set dni_cipher=?, name_cipher=?, dob_cipher=?, address_cipher=? where id=?", 
                enc, enc, enc, enc, evId);
        }

        // 3. Anonymize KYC
        int updatedKyc = s.db.update("update cs_identity_verification set evidence_json=?, provider_ref=? where account_id=? and entity_id=?",
            "{\"erased\":true}", "ERASED-" + id(), targetAccountId, i.entityId());

        // 4. Anonymize Account (username is unique globally)
        int updatedAcct = s.db.update("update cs_account set username=?, password_hash=?, active=false where id=?", 
            "erased-" + targetAccountId, "ERASED", targetAccountId);
            
        if(updatedAcct==1) LoginChallengeInvalidation.accountChanged(s.db,targetAccountId,System.currentTimeMillis());
        s.audit.append(i.entityId(), i.accountId(), "ERASURE_REQUEST_EXECUTED", targetAccountId);

        return Map.of(
            "status", "ERASED",
            "targetAccountId", targetAccountId,
            "recordsAnonymized", Map.of("account", updatedAcct, "kyc", updatedKyc, "evidence", updatedEvidence)
        );
    }
}
