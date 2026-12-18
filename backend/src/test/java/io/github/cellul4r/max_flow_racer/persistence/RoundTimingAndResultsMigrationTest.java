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

/**
 * V5: round timing, the game's end, and round points (LIVE-SESSION LS-4c),
 * checked in plain SQL. Each test saves a game at version 4, as the app did
 * before LS-4, and then migrates on to version 5, so every test also shows
 * those rows still fit. Times are stored once: an attempt has no end time of
 * its own, because it closes when its round ends.
 */
class RoundTimingAndResultsMigrationTest extends MigrationTestSupport {
    private static final String CHECK_VIOLATION = "23514";

    /** Round 1 of the running game: a 5-minute limit, a 5-second countdown from 10:00:00. */
    private static final String COUNTDOWN = "'2026-12-15T10:00:00Z'";
    private static final String GO = "'2026-12-15T10:00:05Z'";
    private static final String DEADLINE = "'2026-12-15T10:05:05Z'";

    private long lobbyGame;
    private long runningGame;
    private long round;
    private long solvingAttempt;
    private long finishedAttempt;

    @BeforeEach
    void saveAGameAtVersion4ThenMigrateToVersion5() throws SQLException {
        assertEquals(4, migrateIsolatedSchema("4"));
        long problem = number("""
                INSERT INTO graph_problems (owner_user_id, difficulty, generation_seed, generator_version, reference_max_flow)
                VALUES (42, 'EASY', 1, 'v1', 5) RETURNING id
                """);
        lobbyGame = game("111111", "LOBBY");
        round(lobbyGame, 1, problem);
        runningGame = game("222222", "IN_ROUND");
        round = round(runningGame, 1, problem);
        round(runningGame, 2, problem);
        solvingAttempt = attempt(round, player(runningGame, "Alex"), "'SOLVING'", "NULL");
        finishedAttempt = attempt(round, player(runningGame, "Sam"), "'VERIFIED_FINISHED'", "'2026-12-15T10:02:00Z'");

        assertEquals(1, migrateFurther("latest"));
    }

    @Test
    void migratesToVersion5WithTheNewColumnsAndIndex() throws SQLException {
        assertEquals("5", flyway.info().current().getVersion().toString());
        assertEquals(List.of("id", "session_id", "round_number", "problem_id", "time_limit_minutes", "state",
                "countdown_started_at", "started_at", "deadline_at", "ended_at", "end_reason"),
                columns("session_rounds"));
        assertEquals("ended_at", columns("game_sessions").getLast());
        assertEquals(List.of("id", "session_id", "round_id", "participant_id", "attempt_revision", "head_step_number",
                "tail_step_number", "status", "incorrect_final_submissions", "verified_finished_at", "created_at",
                "updated_at", "completion_points"), columns("player_attempts"), "an attempt has no end time of its own");
        assertEquals(List.of("session_rounds_running_deadline_idx"), strings("""
                SELECT indexname FROM pg_indexes
                WHERE schemaname = current_schema() AND indexname = 'session_rounds_running_deadline_idx'
                """));
        assertEquals(0, flyway.migrate().migrationsExecuted);
        assertTrue(flyway.validateWithResult().validationSuccessful);
    }

    @Test
    void rowsSavedBeforeVersion5StayAsTheyWere() throws SQLException {
        assertEquals(List.of("LOBBY", "IN_ROUND"),
                strings("SELECT state FROM game_sessions WHERE ended_at IS NULL ORDER BY id"));
        assertEquals(3, number("""
                SELECT count(*) FROM session_rounds
                WHERE state = 'PENDING' AND num_nonnulls(countdown_started_at, started_at, deadline_at, ended_at,
                                                         end_reason) = 0
                """));
        assertEquals(List.of("SOLVING", "VERIFIED_FINISHED"),
                strings("SELECT status FROM player_attempts WHERE completion_points IS NULL ORDER BY id"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource
    void acceptsEveryRealRound(String name, Map<String, String> values) throws SQLException {
        execute(roundUpdate(values));

        assertEquals(1, number("SELECT count(*) FROM session_rounds WHERE id = " + round));
    }

    static Stream<Arguments> acceptsEveryRealRound() {
        return Stream.of(
                Arguments.of("pending", Map.of()),
                Arguments.of("counting down", started("COUNTDOWN")),
                Arguments.of("open", started("ACTIVE")),
                Arguments.of("time up at the deadline", ended("TIME_UP", DEADLINE)),
                Arguments.of("ended by the host during the countdown", ended("HOST", "'2026-12-15T10:00:02Z'")),
                Arguments.of("ended by the host while open", ended("HOST", "'2026-12-15T10:03:00Z'")),
                Arguments.of("everyone finished at the start", ended("ALL_FINISHED", GO)),
                Arguments.of("everyone finished while open", ended("ALL_FINISHED", "'2026-12-15T10:04:00Z'")));
    }

    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource
    void refusesARoundNoRealGameCanHave(String constraint, String name, Map<String, String> values) {
        rejects(CHECK_VIOLATION, constraint, roundUpdate(values));
    }

    static Stream<Arguments> refusesARoundNoRealGameCanHave() {
        return Stream.of(
                Arguments.of("session_rounds_times_match_state", "pending with a countdown",
                        Map.of("countdown_started_at", COUNTDOWN)),
                Arguments.of("session_rounds_times_match_state", "counting down without a start",
                        with(started("COUNTDOWN"), "started_at", "NULL")),
                Arguments.of("session_rounds_times_match_state", "open with an end time",
                        with(started("ACTIVE"), "ended_at", "'2026-12-15T10:03:00Z'")),
                Arguments.of("session_rounds_times_match_state", "open with an end reason",
                        with(started("ACTIVE"), "end_reason", "'HOST'")),
                Arguments.of("session_rounds_times_match_state", "ended without a reason",
                        with(ended("HOST", "'2026-12-15T10:03:00Z'"), "end_reason", "NULL")),
                Arguments.of("session_rounds_times_match_state", "ended without an end time",
                        with(ended("HOST", "'2026-12-15T10:03:00Z'"), "ended_at", "NULL")),
                Arguments.of("session_rounds_times_match_state", "ended without its start times",
                        Map.of("state", "'ENDED'", "ended_at", DEADLINE, "end_reason", "'TIME_UP'")),
                Arguments.of("session_rounds_end_reason", "an unknown reason",
                        ended("DNF", "'2026-12-15T10:03:00Z'")),
                Arguments.of("session_rounds_start_after_countdown", "a start at the countdown",
                        Map.of("state", "'COUNTDOWN'", "countdown_started_at", GO, "started_at", GO,
                                "deadline_at", DEADLINE)),
                Arguments.of("session_rounds_deadline", "a deadline one second past the time limit",
                        with(started("ACTIVE"), "deadline_at", "'2026-12-15T10:05:06Z'")),
                Arguments.of("session_rounds_ending_fits_reason", "time up before the deadline",
                        ended("TIME_UP", "'2026-12-15T10:05:04Z'")),
                Arguments.of("session_rounds_ending_fits_reason", "ended by the host before the countdown",
                        ended("HOST", "'2026-12-15T09:59:59Z'")),
                Arguments.of("session_rounds_ending_fits_reason", "ended by the host at the deadline",
                        ended("HOST", DEADLINE)),
                Arguments.of("session_rounds_ending_fits_reason", "everyone finished during the countdown",
                        ended("ALL_FINISHED", "'2026-12-15T10:00:04Z'")),
                Arguments.of("session_rounds_ending_fits_reason", "everyone finished at the deadline",
                        ended("ALL_FINISHED", DEADLINE)));
    }

    @Test
    void aGameHasAnEndTimeExactlyWhenItIsFinished() throws SQLException {
        rejects(CHECK_VIOLATION, "game_sessions_ended_at", gameUpdate("'FINISHED'", "NULL"));
        rejects(CHECK_VIOLATION, "game_sessions_ended_at", gameUpdate("'BETWEEN_ROUNDS'", "'2026-12-15T11:00:00Z'"));
        rejects(CHECK_VIOLATION, "game_sessions_ended_after_launch",
                gameUpdate("'FINISHED'", "'2026-12-15T08:59:59Z'"));

        execute(gameUpdate("'FINISHED'", "'2026-12-15T11:00:00Z'"));

        assertEquals(List.of("FINISHED"), strings("SELECT state FROM game_sessions WHERE ended_at IS NOT NULL"));
    }

    @Test
    void attemptPointsFollowTheStatus() throws SQLException {
        execute(attemptUpdate(finishedAttempt, "'VERIFIED_FINISHED'", "0"));
        execute(attemptUpdate(finishedAttempt, "'VERIFIED_FINISHED'", "1000"));
        execute(attemptUpdate(solvingAttempt, "'TIMEOUT'", "0"));
        execute(attemptUpdate(solvingAttempt, "'ENDED_BY_HOST'", "0"));
        execute(attemptUpdate(solvingAttempt, "'SOLVING'", "NULL"));

        rejects(CHECK_VIOLATION, "player_attempts_completion_points", attemptUpdate(solvingAttempt, "'SOLVING'", "0"));
        rejects(CHECK_VIOLATION, "player_attempts_completion_points",
                attemptUpdate(solvingAttempt, "'TIMEOUT'", "NULL"));
        rejects(CHECK_VIOLATION, "player_attempts_completion_points",
                attemptUpdate(solvingAttempt, "'ENDED_BY_HOST'", "5"));
        rejects(CHECK_VIOLATION, "player_attempts_completion_points_range",
                attemptUpdate(finishedAttempt, "'VERIFIED_FINISHED'", "-1"));
        rejects(CHECK_VIOLATION, "player_attempts_completion_points_range",
                attemptUpdate(finishedAttempt, "'VERIFIED_FINISHED'", "1001"));
    }

    /** The three start times of a round that is counting down or open. */
    private static Map<String, String> started(String state) {
        return Map.of("state", "'" + state + "'", "countdown_started_at", COUNTDOWN, "started_at", GO,
                "deadline_at", DEADLINE);
    }

    private static Map<String, String> ended(String reason, String endedAt) {
        return with(with(started("ENDED"), "ended_at", endedAt), "end_reason", "'" + reason + "'");
    }

    private static Map<String, String> with(Map<String, String> values, String column, String value) {
        var changed = new LinkedHashMap<>(values);
        changed.put(column, value);
        return changed;
    }

    /** Sets round 1 of the running game: PENDING with no times, then {@code values} on top. */
    private String roundUpdate(Map<String, String> values) {
        var columns = new LinkedHashMap<String, String>();
        columns.put("state", "'PENDING'");
        Stream.of("countdown_started_at", "started_at", "deadline_at", "ended_at", "end_reason")
                .forEach(column -> columns.put(column, "NULL"));
        columns.putAll(values);
        return "UPDATE session_rounds SET "
                + columns.entrySet().stream()
                        .map(entry -> entry.getKey() + " = " + entry.getValue())
                        .collect(Collectors.joining(", "))
                + " WHERE id = " + round;
    }

    private String gameUpdate(String state, String endedAt) {
        return "UPDATE game_sessions SET state = %s, ended_at = %s WHERE id = %d".formatted(state, endedAt, lobbyGame);
    }

    /** A verified finish keeps its finish time; any other status has none. */
    private static String attemptUpdate(long attempt, String status, String points) {
        String finishedAt = status.equals("'VERIFIED_FINISHED'") ? "'2026-12-15T10:02:00Z'" : "NULL";
        return "UPDATE player_attempts SET status = %s, verified_finished_at = %s, completion_points = %s WHERE id = %d"
                .formatted(status, finishedAt, points, attempt);
    }

    private long game(String code, String state) throws SQLException {
        return number("""
                INSERT INTO game_sessions (host_user_id, join_code, title, difficulty, mode, penalties_enabled,
                                           spectating_enabled, state, launched_at)
                VALUES (42, '%s', 'Friday race', 'EASY', 'CHALLENGE', true, false, '%s', '2026-12-15T09:00:00Z')
                RETURNING id
                """.formatted(code, state));
    }

    private long round(long game, int number, long problem) throws SQLException {
        return number("""
                INSERT INTO session_rounds (session_id, round_number, problem_id, time_limit_minutes, state)
                VALUES (%d, %d, %d, 5, 'PENDING') RETURNING id
                """.formatted(game, number, problem));
    }

    private long player(long game, String nickname) throws SQLException {
        return number("""
                INSERT INTO participants (session_id, nickname, avatar, seat_token_digest, joined_at)
                VALUES (%d, '%s', 'STAR', '%064x', '2026-12-15T09:30:00Z') RETURNING id
                """.formatted(game, nickname, nickname.hashCode() & 0xffffff));
    }

    private long attempt(long roundId, long player, String status, String finishedAt) throws SQLException {
        return number("""
                INSERT INTO player_attempts (session_id, round_id, participant_id, attempt_revision, status,
                                             incorrect_final_submissions, verified_finished_at, created_at, updated_at)
                VALUES (%d, %d, %d, 1, %s, 0, %s, '2026-12-15T10:01:00Z', '2026-12-15T10:02:00Z') RETURNING id
                """.formatted(runningGame, roundId, player, status, finishedAt));
    }
}
