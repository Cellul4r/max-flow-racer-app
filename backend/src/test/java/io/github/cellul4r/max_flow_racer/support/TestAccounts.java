package io.github.cellul4r.max_flow_racer.support;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcOperations;

import io.github.cellul4r.max_flow_racer.account.domain.Password;
import io.github.cellul4r.max_flow_racer.account.infrastructure.security.Argon2PasswordHasher;

/** Accounts for the hosts in a test: a problem, a saved game and a live game always belong to one. */
public final class TestAccounts {
    private static final String TEST_PASSWORD_HASH =
            new Argon2PasswordHasher().hash(Password.of("blue-river7")).value();

    private TestAccounts() {
    }

    /** A host that no other test knows, so tests never see each other's games. */
    public static long newHost(JdbcOperations jdbc) {
        return jdbc.queryForObject("""
                INSERT INTO app_users (email, created_at) VALUES (?, CURRENT_TIMESTAMP) RETURNING id
                """, Long.class, "host-" + UUID.randomUUID() + "@school.com");
    }

    /** A host with password {@code blue-river7} ready to log in, without sending confirmation emails. */
    public static long newHostWithPassword(JdbcOperations jdbc, String email) {
        long id = jdbc.queryForObject("""
                INSERT INTO app_users (email, created_at, email_confirmed_at)
                VALUES (?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP) RETURNING id
                """, Long.class, email);
        jdbc.update("INSERT INTO password_credentials (user_id, password_hash) VALUES (?, ?)",
                id, TEST_PASSWORD_HASH);
        return id;
    }

    /** The account of someone who registered with this email. */
    public static long withEmail(JdbcOperations jdbc, String email) {
        return jdbc.queryForObject("SELECT id FROM app_users WHERE email = ?", Long.class, email);
    }

    /** Accounts with exactly these numbers, for tests that name their owners themselves. */
    public static void withIds(JdbcOperations jdbc, long... accountIds) {
        for (long id : accountIds) {
            jdbc.update("""
                    INSERT INTO app_users (id, email, created_at) OVERRIDING SYSTEM VALUE
                    VALUES (?, ?, CURRENT_TIMESTAMP) ON CONFLICT DO NOTHING
                    """, id, "owner-" + id + "@school.com");
        }
    }
}
