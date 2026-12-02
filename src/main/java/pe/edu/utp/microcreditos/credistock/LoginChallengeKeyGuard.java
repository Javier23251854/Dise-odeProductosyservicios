package pe.edu.utp.microcreditos.credistock;

import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;

/** After H2 schema bootstrap (80), require keys for still-live challenges. */
@Configuration
class LoginChallengeKeyGuard {
    // Distinct from the configuration bean's default name loginChallengeKeyGuard.
    @Bean("loginChallengeKeyGuardRunner")
    @Order(85)
    ApplicationRunner loginChallengeKeyGuard(JdbcTemplate db, KeyRing keys) {
        return args -> {
            for (String version : db.queryForList(
                    "select distinct key_version from cs_login_challenge where status in ('PENDING_DELIVERY','READY') and expires_at>?",
                    String.class, System.currentTimeMillis()))
                keys.key("otp", version);
            for(String version:db.queryForList(
                    "select distinct otp_key_version from cs_onboarding_session where status='PENDING_OTP' and consumed_at is null and expires_at>? and otp_key_version is not null",
                    String.class,System.currentTimeMillis()))
                keys.key("otp",version);
        };
    }
}
