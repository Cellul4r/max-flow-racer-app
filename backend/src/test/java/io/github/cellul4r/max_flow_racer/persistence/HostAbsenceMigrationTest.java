package io.github.cellul4r.max_flow_racer.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * V6: when the host left and why a game finished (LIVE-SESSION LS-7b),
 * checked in plain SQL. Each test saves games at version 5, as the app did
 * before LS-7, and then migrates on to version 6, so every test also shows
 * those rows still fit. Only the moment the host left is stored; the grace
 * and suspension lengths stay in the domain, so saved rows keep working if
 * they change. Whether the end reason fits the rounds spans rows, so
 * GameSession checks it when a game is loaded.
 */
class HostAbsenceMigrationTest extends MigrationTestSupport {
    private static final String CHECK_VIOLATION = "23514";
    private static final String LAUNCHED = "'2026-12-22T09:00:00Z'";

    private long lobbyGame;
    private long finishedGame;

    @BeforeEach
    void saveGamesAtVersion5ThenMigrateToVersion6() throws SQLException {
        assertEquals(5, migrateIsolatedSchema("5"));
        lobbyGame = game("111111", "'LOBBY'", "NULL");
        finishedGame = game("222222", "'FINISHED'", "'2026-12-22T10:00:00Z'");

        assertEquals(1, migrateFurther("6"));
    }

    @Test
    void migratesToVersion6WithTheNewColumnsAndIndex() throws SQLException {
        assertEquals("6", flyway.info().current().getVersion().toString());
        List<String> columns = columns("game_sessions");
        assertEquals(List.of("ended_at", "host_disconnected_at", "end_reason"),
                columns.subList(columns.size() - 3, columns.size()));
        assertEquals(List.of("game_sessions_host_away_idx"), strings("""
                SELECT indexname FROM pg_indexes
                WHERE schemaname = current_schema() AND indexname = 'game_sessions_host_away_idx'
                """));
        assertEquals(0, flyway.migrate().migrationsExecuted);
        assertTrue(flyway.validateWithResult().validationSuccessful);
    }

    @Test
    void gamesFinishedBeforeVersion6CompletedAndOthersHaveNoReason() throws SQLException {
        assertEquals(List.of("COMPLETED"),
                strings("SELECT end_reason FROM game_sessions WHERE id = " + finishedGame));
        assertEquals(1, number("""
                SELECT count(*) FROM game_sessions
                WHERE id = %d AND end_reason IS NULL AND host_disconnected_at IS NULL
                """.formatted(lobbyGame)));
        assertEquals(0, number("SELECT count(*) FROM game_sessions WHERE host_disconnected_at IS NOT NULL"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource
    void acceptsEveryRealGame(String name, String update) throws SQLException {
        execute(update.formatted(lobbyGame));

        assertEquals(1, number("SELECT count(*) FROM game_sessions WHERE id = " + lobbyGame));
    }

    static Stream<Arguments> acceptsEveryRealGame() {
        return Stream.of(
                Arguments.of("a lobby whose host is present", gameUpdate("'LOBBY'", "NULL", "NULL", "NULL")),
                Arguments.of("a lobby whose host left at launch",
                        gameUpdate("'LOBBY'", "NULL", "NULL", LAUNCHED)),
                Arguments.of("a round running while the host is away",
                        gameUpdate("'IN_ROUND'", "NULL", "NULL", "'2026-12-22T09:30:00Z'")),
                Arguments.of("completed while the host was away",
                        gameUpdate("'FINISHED'", "'2026-12-22T10:00:00Z'", "'COMPLETED'", "'2026-12-22T09:58:00Z'")),
                Arguments.of("closed after the host left",
                        gameUpdate("'FINISHED'", "'2026-12-22T09:37:00Z'", "'HOST_LEFT'", "'2026-12-22T09:30:00Z'")),
                Arguments.of("closed at the moment the host left",
                        gameUpdate("'FINISHED'", "'2026-12-22T09:30:00Z'", "'HOST_LEFT'", "'2026-12-22T09:30:00Z'")));
    }

    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource
    void refusesAGameNoRealHostCanLeave(String constraint, String name, String update) {
        rejects(CHECK_VIOLATION, constraint, update.formatted(lobbyGame));
    }

    static Stream<Arguments> refusesAGameNoRealHostCanLeave() {
        return Stream.of(
                Arguments.of("game_sessions_end_reason_when_finished", "a lobby with an end reason",
                        gameUpdate("'LOBBY'", "NULL", "'COMPLETED'", "NULL")),
                Arguments.of("game_sessions_end_reason_when_finished", "finished without a reason",
                        gameUpdate("'FINISHED'", "'2026-12-22T10:00:00Z'", "NULL", "NULL")),
                Arguments.of("game_sessions_end_reason", "an unknown reason",
                        gameUpdate("'FINISHED'", "'2026-12-22T10:00:00Z'", "'ABANDONED'", "NULL")),
                Arguments.of("game_sessions_host_left_after_disconnect", "closed for a host who never left",
                        gameUpdate("'FINISHED'", "'2026-12-22T10:00:00Z'", "'HOST_LEFT'", "NULL")),
                Arguments.of("game_sessions_host_left_after_disconnect", "closed before the host left",
                        gameUpdate("'FINISHED'", "'2026-12-22T10:00:00Z'", "'HOST_LEFT'", "'2026-12-22T10:00:01Z'")),
                Arguments.of("game_sessions_disconnected_after_launch", "the host left before the launch",
                        gameUpdate("'LOBBY'", "NULL", "NULL", "'2026-12-22T08:59:59Z'")));
    }

    /** Sets the lobby game's state, end, end reason, and absence; its ID is filled in with formatted. */
    private static String gameUpdate(String state, String endedAt, String endReason, String disconnectedAt) {
        return ("UPDATE game_sessions SET state = " + state + ", ended_at = " + endedAt + ", end_reason = " + endReason
                + ", host_disconnected_at = " + disconnectedAt + " WHERE id = %d");
    }

    private long game(String code, String state, String endedAt) throws SQLException {
        return number("""
                INSERT INTO game_sessions (host_user_id, join_code, title, difficulty, mode, penalties_enabled,
                                           spectating_enabled, state, launched_at, ended_at)
                VALUES (42, '%s', 'Friday race', 'EASY', 'GUIDED', false, false, %s, %s, %s)
                RETURNING id
                """.formatted(code, state, LAUNCHED, endedAt));
    }
}
