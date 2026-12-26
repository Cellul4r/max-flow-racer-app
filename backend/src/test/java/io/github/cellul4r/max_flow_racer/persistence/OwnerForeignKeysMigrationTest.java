package io.github.cellul4r.max_flow_racer.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * V10: problems, saved games and live games belong to an account (HOST-AUTH
 * HA-3), checked in plain SQL. Each test saves rows at version 9 and then
 * migrates on, as the development database does.
 */
class OwnerForeignKeysMigrationTest extends MigrationTestSupport {
    private static final String FOREIGN_KEY_VIOLATION = "23503";

    @BeforeEach
    void startAtVersion9() throws SQLException {
        assertEquals(9, migrateIsolatedSchema("9"));
    }

    @Test
    void everyRowIsKeptWithItsOwner() throws SQLException {
        execute(problemOf(1));
        execute(problemOf(7));
        execute(savedGameOf(7));
        execute(liveGameOf(990_001));

        assertEquals(1, migrateFurther("10"));

        assertEquals(List.of("1", "7"), strings("SELECT owner_user_id FROM graph_problems ORDER BY id"));
        assertEquals(List.of("7"), strings("SELECT owner_user_id FROM game_configurations"));
        assertEquals(List.of("990001"), strings("SELECT host_user_id FROM game_sessions"));
        assertTrue(flyway.validateWithResult().validationSuccessful);
    }

    @Test
    void onlyAnOwnerWithoutAnAccountGetsAPlaceholder() throws SQLException {
        long ann = account("ann@school.com");
        execute(savedGameOf(ann));
        execute(problemOf(7));
        execute(liveGameOf(8));

        migrateFurther("10");

        assertEquals(List.of(ann + " ann@school.com", "7 owner-7@dev.invalid", "8 owner-8@dev.invalid"),
                strings("SELECT id || ' ' || email FROM app_users ORDER BY id"));
    }

    @Test
    void theNextAccountGetsAnIdAboveEveryPlaceholder() throws SQLException {
        execute(savedGameOf(990_001));

        migrateFurther("10");

        assertEquals(990_002, account("ann@school.com"));
    }

    /** The database of a developer who started after V8: host 1 has games, and nobody has registered yet. */
    @Test
    void host1OfAFreshDevelopmentDatabaseKeepsTheirNumber() throws SQLException {
        execute(savedGameOf(1));

        migrateFurther("10");

        assertEquals(List.of("1 owner-1@dev.invalid"), strings("SELECT id || ' ' || email FROM app_users"));
        assertEquals(2, account("ann@school.com"));
    }

    /** The number of an account that is gone would let the next person inherit whatever still names it. */
    @Test
    void aNumberThatWasUsedBeforeIsNeverGivenAgain() throws SQLException {
        account("ann@school.com");
        long ben = account("ben@school.com");
        execute("DELETE FROM app_users WHERE id = " + ben);

        migrateFurther("10");

        assertEquals(ben + 1, account("cleo@school.com"));
    }

    @Test
    void aFreshDatabaseHasNoAccountAndStartsAtId1() throws SQLException {
        migrateFurther("10");

        assertEquals(0, number("SELECT count(*) FROM app_users"));
        assertEquals(1, account("ann@school.com"));
    }

    @Test
    void fromNowOnEveryOwnerNeedsAnAccount() throws SQLException {
        migrateFurther("10");

        rejects(FOREIGN_KEY_VIOLATION, "graph_problems_owner_fk", problemOf(42));
        rejects(FOREIGN_KEY_VIOLATION, "game_configurations_owner_fk", savedGameOf(42));
        rejects(FOREIGN_KEY_VIOLATION, "game_sessions_host_fk", liveGameOf(42));

        long ann = account("ann@school.com");
        execute(problemOf(ann));
        execute(savedGameOf(ann));
        execute(liveGameOf(ann));
    }

    /** Nothing in the program deletes an account yet; whoever adds it decides what happens to its games. */
    @Test
    void anAccountWithGamesCantBeDeleted() throws SQLException {
        migrateFurther("10");
        long ann = account("ann@school.com");
        execute(savedGameOf(ann));

        rejects(FOREIGN_KEY_VIOLATION, "game_configurations_owner_fk", "DELETE FROM app_users WHERE id = " + ann);
    }

    private long account(String email) throws SQLException {
        return number("""
                INSERT INTO app_users (email, created_at) VALUES ('%s', '2026-12-26T10:00:00Z') RETURNING id
                """.formatted(email));
    }

    private static String problemOf(long owner) {
        return """
                INSERT INTO graph_problems (owner_user_id, difficulty, generation_seed, generator_version,
                                            reference_max_flow)
                VALUES (%d, 'EASY', 5, 'v1', 10)
                """.formatted(owner);
    }

    private static String savedGameOf(long owner) {
        return """
                INSERT INTO game_configurations (owner_user_id, title, difficulty, mode, penalties_enabled,
                                                 spectating_enabled, created_at, updated_at)
                VALUES (%d, 'Friday race', 'EASY', 'GUIDED', false, false, '2026-12-26T09:00:00Z',
                        '2026-12-26T09:00:00Z')
                """.formatted(owner);
    }

    private static String liveGameOf(long host) {
        return """
                INSERT INTO game_sessions (host_user_id, join_code, title, difficulty, mode, penalties_enabled,
                                           spectating_enabled, state, launched_at)
                VALUES (%d, '482915', 'Friday race', 'EASY', 'GUIDED', false, false, 'LOBBY',
                        '2026-12-26T09:00:00Z')
                """.formatted(host);
    }
}
