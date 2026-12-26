package io.github.cellul4r.max_flow_racer.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * V7: a game can also close because its host ended it or because it was open
 * for too long (LIVE-SESSION LS-8b), checked in plain SQL. Each test saves
 * games at version 6 and then migrates on, so every test also shows those
 * rows still fit. How long is too long stays in the domain.
 */
class GameClosingReasonsMigrationTest extends MigrationTestSupport {
    private static final String CHECK_VIOLATION = "23514";

    private long lobbyGame;

    @BeforeEach
    void saveGamesAtVersion6ThenMigrateToVersion7() throws SQLException {
        assertEquals(6, migrateIsolatedSchema("6"));
        lobbyGame = game("111111", "'LOBBY'", "NULL", "NULL", "NULL");
        game("222222", "'FINISHED'", "'2026-12-22T10:00:00Z'", "'COMPLETED'", "NULL");
        game("333333", "'FINISHED'", "'2026-12-22T09:37:00Z'", "'HOST_LEFT'", "'2026-12-22T09:30:00Z'");

        assertEquals(1, migrateFurther("7"));
    }

    @Test
    void migratesToVersion7AndKeepsTheSavedReasons() throws SQLException {
        assertEquals("7", flyway.info().current().getVersion().toString());
        assertEquals(List.of("COMPLETED", "HOST_LEFT"),
                strings("SELECT end_reason FROM game_sessions WHERE end_reason IS NOT NULL ORDER BY join_code"));
        assertEquals(List.of("game_sessions_waiting_idx"), strings("""
                SELECT indexname FROM pg_indexes
                WHERE schemaname = current_schema() AND indexname = 'game_sessions_waiting_idx'
                """));
        assertEquals(0, flyway.migrate().migrationsExecuted);
        assertTrue(flyway.validateWithResult().validationSuccessful);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ENDED_BY_HOST", "OPEN_TOO_LONG"})
    void aGameCanCloseForTheNewReasonsWithItsHostPresentOrAway(String reason) throws SQLException {
        execute(finish(reason, "NULL"));
        execute(finish(reason, "'2026-12-22T09:30:00Z'"));

        assertEquals(List.of(reason), strings("SELECT end_reason FROM game_sessions WHERE id = " + lobbyGame));
    }

    @Test
    void theOldRulesStillHold() {
        rejects(CHECK_VIOLATION, "game_sessions_end_reason", finish("ABANDONED", "NULL"));
        rejects(CHECK_VIOLATION, "game_sessions_host_left_after_disconnect", finish("HOST_LEFT", "NULL"));
        rejects(CHECK_VIOLATION, "game_sessions_end_reason_when_finished",
                "UPDATE game_sessions SET end_reason = 'ENDED_BY_HOST' WHERE id = " + lobbyGame);
    }

    private String finish(String reason, String disconnectedAt) {
        return """
                UPDATE game_sessions SET state = 'FINISHED', ended_at = '2026-12-22T17:00:00Z', end_reason = '%s',
                                         host_disconnected_at = %s
                WHERE id = %d
                """.formatted(reason, disconnectedAt, lobbyGame);
    }

    private long game(String code, String state, String endedAt, String endReason, String disconnectedAt)
            throws SQLException {
        return number("""
                INSERT INTO game_sessions (host_user_id, join_code, title, difficulty, mode, penalties_enabled,
                                           spectating_enabled, state, launched_at, ended_at, end_reason,
                                           host_disconnected_at)
                VALUES (42, '%s', 'Friday race', 'EASY', 'GUIDED', false, false, %s, '2026-12-22T09:00:00Z', %s, %s, %s)
                RETURNING id
                """.formatted(code, state, endedAt, endReason, disconnectedAt));
    }
}
