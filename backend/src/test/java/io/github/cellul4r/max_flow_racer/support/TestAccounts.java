package io.github.cellul4r.max_flow_racer.support;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcOperations;

/** Accounts for the hosts in a test: a problem, a saved game and a live game always belong to one. */
public final class TestAccounts {
    private TestAccounts() {
    }

    /** A host that no other test knows, so tests never see each other's games. */
    public static long newHost(JdbcOperations jdbc) {
        return jdbc.queryForObject("""
                INSERT INTO app_users (email, created_at) VALUES (?, CURRENT_TIMESTAMP) RETURNING id
                """, Long.class, "host-" + UUID.randomUUID() + "@school.com");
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
