package io.github.cellul4r.max_flow_racer.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * V8: accounts and their password hashes (HOST-AUTH HA-1b), checked in plain
 * SQL. Each test saves a problem, a configuration and a game of three owners
 * at version 7 and then migrates on, as the development database does.
 */
class AccountTablesMigrationTest extends MigrationTestSupport {
    private static final String CHECK_VIOLATION = "23514";
    private static final String UNIQUE_VIOLATION = "23505";
    private static final String FOREIGN_KEY_VIOLATION = "23503";
    private static final String HASH = "$argon2id$v=19$m=19456,t=2,p=1$c2FsdHNhbHQ$aGFzaGhhc2g";

    @BeforeEach
    void saveGamesOfThreeOwnersAtVersion7ThenMigrateToVersion8() throws SQLException {
        assertEquals(7, migrateIsolatedSchema("7"));
        execute("""
                INSERT INTO graph_problems (owner_user_id, difficulty, generation_seed, generator_version,
                                            reference_max_flow)
                VALUES (1, 'EASY', 5, 'v1', 10)
                """);
        execute("""
                INSERT INTO game_configurations (owner_user_id, title, difficulty, mode, penalties_enabled,
                                                 spectating_enabled, created_at, updated_at)
                VALUES (7, 'Friday race', 'EASY', 'GUIDED', false, false, '2026-12-22T09:00:00Z',
                        '2026-12-22T09:00:00Z')
                """);
        execute("""
                INSERT INTO game_sessions (host_user_id, join_code, title, difficulty, mode, penalties_enabled,
                                           spectating_enabled, state, launched_at)
                VALUES (990001, '482915', 'Friday race', 'EASY', 'GUIDED', false, false, 'LOBBY',
                        '2026-12-22T09:00:00Z')
                """);
        migrateFurther("8");
    }

    @Test
    void migratesToVersion8WithBothTables() throws SQLException {
        assertEquals("8", flyway.info().current().getVersion().toString());
        assertEquals(List.of("id", "email", "created_at"), columns("app_users"));
        assertEquals(List.of("user_id", "password_hash"), columns("password_credentials"));
        assertEquals(0, flyway.migrate().migrationsExecuted);
        assertTrue(flyway.validateWithResult().validationSuccessful);
    }

    @Test
    void oneEmailHasOneAccount() throws SQLException {
        account("ann@school.com");

        rejects(UNIQUE_VIOLATION, "app_users_email_unique", accountSql("ann@school.com"));
    }

    @ParameterizedTest
    @MethodSource("emailsInTheWrongForm")
    void anEmailIsSavedInOneFormOnly(String email) {
        rejects(CHECK_VIOLATION, "app_users_email", accountSql(email));
    }

    static List<String> emailsInTheWrongForm() {
        return List.of("", "Ann@School.com", " ann@school.com", "ann@school.com ",
                "a".repeat(244) + "@school.com"); // 255 characters
    }

    @Test
    void aPlainPasswordIsNeverSaved() throws SQLException {
        long ann = account("ann@school.com");

        rejects(CHECK_VIOLATION, "password_credentials_hash", passwordSql(ann, "blue-river7"));
        execute(passwordSql(ann, HASH));
    }

    @Test
    void aPasswordBelongsToAnAccount() {
        rejects(FOREIGN_KEY_VIOLATION, "password_credentials_user_fk", passwordSql(555, HASH));
    }

    @Test
    void deletingAnAccountDeletesItsPassword() throws SQLException {
        long ann = account("ann@school.com");
        execute(passwordSql(ann, HASH));

        execute("DELETE FROM app_users WHERE id = " + ann);

        assertEquals(0, number("SELECT count(*) FROM password_credentials"));
    }

    /** Without these, the first person to register would get ID 1 and with it somebody's games. */
    @Test
    void everyOwnerInUseHasAReservedAccountAndKeepsTheirGames() throws SQLException {
        assertEquals(List.of("1 owner-1@dev.invalid", "7 owner-7@dev.invalid", "990001 owner-990001@dev.invalid"),
                strings("SELECT id || ' ' || email FROM app_users ORDER BY id"));
        assertEquals(0, number("SELECT count(*) FROM password_credentials"));
        assertEquals(1, number("SELECT owner_user_id FROM graph_problems"));
        assertEquals(7, number("SELECT owner_user_id FROM game_configurations"));
        assertEquals(990001, number("SELECT host_user_id FROM game_sessions"));
    }

    @Test
    void theNextAccountGetsAnIdAboveEveryReservedOne() throws SQLException {
        assertEquals(990002, account("ann@school.com"));
    }

    @Test
    void anEmptyDatabaseReservesNothingAndStartsAtId1() throws SQLException {
        dropIsolatedSchema();
        assertEquals(8, migrateIsolatedSchema("8"));

        assertEquals(0, number("SELECT count(*) FROM app_users"));
        assertEquals(1, account("ann@school.com"));
    }

    @Test
    void anAccountIdIsPositive() {
        rejects(CHECK_VIOLATION, "app_users_positive_id", """
                INSERT INTO app_users (id, email, created_at) OVERRIDING SYSTEM VALUE
                VALUES (0, 'ann@school.com', '2026-12-24T10:00:00Z')
                """);
    }

    private long account(String email) throws SQLException {
        return number(accountSql(email) + " RETURNING id");
    }

    private static String accountSql(String email) {
        return "INSERT INTO app_users (email, created_at) VALUES ('%s', '2026-12-24T10:00:00Z')".formatted(email);
    }

    private static String passwordSql(long userId, String hash) {
        return "INSERT INTO password_credentials (user_id, password_hash) VALUES (%d, '%s')".formatted(userId, hash);
    }
}
