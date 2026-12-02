package pe.edu.utp.microcreditos.credistock;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Called only after the corresponding account or membership UPDATE, inside its transaction.
 * No extra account lock is acquired from a membership writer holding the actor's session.
 * Future writers of eligibility state must participate in this protocol.
 */
public final class LoginChallengeInvalidation {
    private LoginChallengeInvalidation() {}

    private static void requireTransaction() {
        if (!TransactionSynchronizationManager.isActualTransactionActive())
            throw new IllegalStateException("Challenge invalidation requires writer transaction");
    }

    public static void accountChanged(JdbcTemplate db, String accountId, long now) {
        requireTransaction();
        // An absent row means no versioned challenge has ever been issued for this account.
        db.update("update cs_login_credential_revision set revision=revision+1 where account_id=?",accountId);
        db.update("update cs_login_challenge set status='SUPERSEDED',terminal_at=case when created_at>? then created_at else ? end "
                +"where account_id=? and status in ('PENDING_DELIVERY','READY')",now,now,accountId);
    }

    static void membershipChanged(JdbcTemplate db, String accountId, String entityId, long now) {
        requireTransaction();
        db.update("update cs_login_challenge set status='SUPERSEDED',terminal_at=case when created_at>? then created_at else ? end "
                +"where account_id=? and entity_id=? and status in ('PENDING_DELIVERY','READY')",now,now,accountId,entityId);
    }
}
