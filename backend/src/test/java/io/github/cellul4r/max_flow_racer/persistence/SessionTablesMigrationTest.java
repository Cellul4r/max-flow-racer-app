package io.github.cellul4r.max_flow_racer.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * V2: live sessions and their frozen rounds (LIVE-SESSION LS-1), checked in
 * plain SQL. It migrates only up to version 2, so later migrations are
 * checked by their own tests.
 */
class SessionTablesMigrationTest extends MigrationTestSupport {
    private static final String CHECK_VIOLATION = "23514";
    private static final String UNIQUE_VIOLATION = "23505";
    private static final String FOREIGN_KEY_VIOLATION = "23503";
    /** ON DELETE RESTRICT reports its own state, not the generic foreign-key one. */
    private static final String RESTRICT_VIOLATION = "23001";
    private static final String NOT_NULL_VIOLATION = "23502";

    @BeforeEach
    void migrateWithAProblemAndAConfiguration() throws SQLException {
        assertEquals(2, migrateIsolatedSchema("2"));
        execute("""
                INSERT INTO graph_problems (owner_user_id, difficulty, generation_seed, generator_version, reference_max_flow)
                VALUES (42, 'EASY', 1, 'v1', 5), (42, 'EASY', 2, 'v1', 7)
                """);
        execute("""
                INSERT INTO game_configurations
                    (owner_user_id, title, difficulty, mode, penalties_enabled, spectating_enabled, created_at, updated_at)
                VALUES (42, 'Friday race', 'EASY', 'CHALLENGE', true, false, '2026-12-01Z', '2026-12-01Z')
                """);
    }

    @Test
    void migratesToVersion2WithTheSessionTablesAndIndexes() throws SQLException {
        assertEquals("2", flyway.info().current().getVersion().toString());
        assertEquals(List.of("game_configurations", "game_sessions", "graph_edges", "graph_nodes", "graph_problems",
                        "round_configurations", "session_rounds"),
                strings("""
                        SELECT table_name FROM information_schema.tables
                        WHERE table_schema = current_schema() AND table_name <> 'flyway_schema_history'
                        ORDER BY table_name
                        """));
        assertEquals(List.of("game_sessions_host_idx", "game_sessions_open_join_code_unique",
                        "game_sessions_source_idx", "session_rounds_problem_idx"),
                strings("""
                        SELECT indexname FROM pg_indexes WHERE schemaname = current_schema()
                        AND indexname IN ('game_sessions_host_idx', 'game_sessions_open_join_code_unique',
                                          'game_sessions_source_idx', 'session_rounds_problem_idx')
                        ORDER BY indexname
                        """));
        assertEquals(0, flyway.migrate().migrationsExecuted);
        assertTrue(flyway.validateWithResult().validationSuccessful);
    }

    @Test
    void keepsALeadingZeroInTheJoinCode() throws SQLException {
        long id = session(Map.of("join_code", "'012345'"));

        assertEquals(List.of("012345"), strings("SELECT join_code FROM game_sessions WHERE id = " + id));
    }

    @ParameterizedTest
    @ValueSource(strings = { "12345", "1234567", "12A456", " 12345", "" })
    void rejectsAJoinCodeThatIsNotSixDigits(String code) {
        rejects(CHECK_VIOLATION, "game_sessions_join_code", sessionSql(Map.of("join_code", "'" + code + "'")));
    }

    @Test
    void aJoinCodeIsUniqueOnlyAmongUnfinishedSessions() throws SQLException {
        session(Map.of("join_code", "'111111'", "state", "'LOBBY'"));
        rejects(UNIQUE_VIOLATION, "game_sessions_open_join_code_unique",
                sessionSql(Map.of("join_code", "'111111'", "state", "'BETWEEN_ROUNDS'")));

        session(Map.of("join_code", "'222222'", "state", "'FINISHED'"));
        session(Map.of("join_code", "'222222'", "state", "'FINISHED'"));
        session(Map.of("join_code", "'222222'", "state", "'LOBBY'"));

        assertEquals(3, number("SELECT count(*) FROM game_sessions WHERE join_code = '222222'"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("sessionCheckViolations")
    void rejectsInvalidSessionValues(String constraint, Map<String, String> changes) {
        rejects(CHECK_VIOLATION, constraint, sessionSql(changes));
    }

    static Stream<Arguments> sessionCheckViolations() {
        return Stream.of(
                Arguments.of("game_sessions_positive_host", Map.of("host_user_id", "0")),
                Arguments.of("game_sessions_title", Map.of("title", "'   '")),
                Arguments.of("game_sessions_difficulty", Map.of("difficulty", "'EXTREME'")),
                Arguments.of("game_sessions_mode", Map.of("mode", "'TIMED'")),
                Arguments.of("game_sessions_penalties", Map.of("mode", "'GUIDED'", "penalties_enabled", "true")),
                Arguments.of("game_sessions_state", Map.of("state", "'PAUSED'")));
    }

    @ParameterizedTest
    @ValueSource(strings = { "host_user_id", "join_code", "title", "difficulty", "mode", "penalties_enabled",
            "spectating_enabled", "state", "launched_at" })
    void requiresEverySessionColumnExceptTheSourceAndDescription(String column) {
        rejects(NOT_NULL_VIOLATION, null, sessionSql(Map.of(column, "NULL")));
    }

    @Test
    void allowsAMissingSourceAndDescription() throws SQLException {
        long id = session(Map.of("source_configuration_id", "NULL", "description", "NULL"));

        assertEquals(1, number("SELECT count(*) FROM game_sessions WHERE id = " + id));
    }

    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource("roundCheckViolations")
    void rejectsInvalidRoundValues(String constraint, String values) throws SQLException {
        long id = session(Map.of());

        rejects(CHECK_VIOLATION, constraint, roundSql(id, values));
    }

    static Stream<Arguments> roundCheckViolations() {
        return Stream.of(
                Arguments.of("session_rounds_number", "0, 1, 5, 'PENDING'"),
                Arguments.of("session_rounds_number", "4, 1, 5, 'PENDING'"),
                Arguments.of("session_rounds_time_limit", "1, 1, 0, 'PENDING'"),
                Arguments.of("session_rounds_state", "1, 1, 5, 'WAITING'"));
    }

    @Test
    void aSessionHasEachRoundNumberOnce() throws SQLException {
        long id = session(Map.of());
        execute(roundSql(id, "1, 1, 5, 'PENDING'"));

        rejects(UNIQUE_VIOLATION, "session_rounds_number_unique", roundSql(id, "1, 2, 10, 'PENDING'"));
    }

    @Test
    void deletingTheConfigurationKeepsTheSessionAndClearsItsSource() throws SQLException {
        long id = session(Map.of());
        execute(roundSql(id, "1, 1, 5, 'PENDING'"));
        execute(roundSql(id, "2, 2, 10, 'PENDING'"));

        execute("DELETE FROM game_configurations WHERE id = 1");

        assertEquals(1, number("SELECT count(*) FROM game_sessions WHERE id = " + id
                + " AND source_configuration_id IS NULL"));
        assertEquals(2, number("SELECT count(*) FROM session_rounds WHERE session_id = " + id));
    }

    @Test
    void protectsTheProblemsAndSessionsThatRoundsUse() throws SQLException {
        long id = session(Map.of());
        execute(roundSql(id, "1, 1, 5, 'PENDING'"));

        rejects(RESTRICT_VIOLATION, "session_rounds_problem_fk", "DELETE FROM graph_problems WHERE id = 1");
        rejects(RESTRICT_VIOLATION, "session_rounds_session_fk", "DELETE FROM game_sessions WHERE id = " + id);
    }

    @Test
    void referencesMustExist() throws SQLException {
        long id = session(Map.of());

        rejects(FOREIGN_KEY_VIOLATION, "game_sessions_source_fk",
                sessionSql(Map.of("source_configuration_id", "999")));
        rejects(FOREIGN_KEY_VIOLATION, "session_rounds_session_fk", roundSql(999, "1, 1, 5, 'PENDING'"));
        rejects(FOREIGN_KEY_VIOLATION, "session_rounds_problem_fk", roundSql(id, "1, 999, 5, 'PENDING'"));
    }

    /** Inserts a valid session with {@code changes} applied and returns its generated ID. */
    private long session(Map<String, String> changes) throws SQLException {
        return number(sessionSql(changes) + " RETURNING id");
    }

    /** A valid LOBBY session insert, with some columns replaced by SQL literals. */
    private static String sessionSql(Map<String, String> changes) {
        var values = new LinkedHashMap<String, String>();
        values.put("source_configuration_id", "1");
        values.put("host_user_id", "42");
        values.put("join_code", "'" + nextCode() + "'");
        values.put("title", "'Friday race'");
        values.put("description", "'Before lunch'");
        values.put("difficulty", "'EASY'");
        values.put("mode", "'CHALLENGE'");
        values.put("penalties_enabled", "true");
        values.put("spectating_enabled", "false");
        values.put("state", "'LOBBY'");
        values.put("launched_at", "'2026-12-03T10:15:30Z'");
        values.putAll(changes);
        return "INSERT INTO game_sessions (" + String.join(", ", values.keySet()) + ") VALUES ("
                + values.values().stream().collect(Collectors.joining(", ")) + ")";
    }

    private static String roundSql(long sessionId, String values) {
        return "INSERT INTO session_rounds (session_id, round_number, problem_id, time_limit_minutes, state) VALUES ("
                + sessionId + ", " + values + ")";
    }

    private static int codes = 100_000;

    /** A different valid code for each insert, so tests collide only on purpose. */
    private static String nextCode() {
        return String.valueOf(codes++);
    }
}
