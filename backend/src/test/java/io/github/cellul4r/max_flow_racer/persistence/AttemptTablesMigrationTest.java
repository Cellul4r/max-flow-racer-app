package io.github.cellul4r.max_flow_racer.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * V4: players' attempts, their moves, and their accepted actions (LIVE-SESSION
 * LS-3c), checked in plain SQL against every migration up to the latest. Each
 * fact is stored once, and the database refuses rows no real attempt can have.
 */
class AttemptTablesMigrationTest extends MigrationTestSupport {
    private static final String CHECK_VIOLATION = "23514";
    private static final String UNIQUE_VIOLATION = "23505";
    private static final String FOREIGN_KEY_VIOLATION = "23503";
    /** ON DELETE RESTRICT reports its own state, not the generic foreign-key one. */
    private static final String RESTRICT_VIOLATION = "23001";

    private static final String PATH = "'[{\"edge\": 1, \"direction\": \"FORWARD\"}, {\"edge\": 4, \"direction\": \"FORWARD\"}]'";
    private static final String EDITS = "'[{\"edge\": 1, \"direction\": \"FORWARD\", \"capacity\": 1}]'";
    private static final String ANSWER = "'{\"expectedHead\": 2, \"maxFlow\": 4, \"sourceSide\": [1], \"cutEdges\": [1, 2]}'";

    private long session;
    private long round;
    private long player;
    private long otherPlayer;
    private long otherRound;
    private long otherGamesPlayer;

    @BeforeEach
    void migrateWithTwoGames() throws SQLException {
        migrateIsolatedSchema("latest");
        long problem = number("""
                INSERT INTO graph_problems (owner_user_id, difficulty, generation_seed, generator_version, reference_max_flow)
                VALUES (42, 'EASY', 1, 'v1', 5) RETURNING id
                """);
        session = session("482915");
        round = round(session, problem);
        player = player(session, "Alex");
        otherPlayer = player(session, "Sam");
        long otherSession = session("777777");
        otherRound = round(otherSession, problem);
        otherGamesPlayer = player(otherSession, "Kim");
    }

    @Test
    void migratesToVersion4WithTheAttemptTables() throws SQLException {
        assertEquals("4", flyway.info().current().getVersion().toString());
        assertEquals(List.of("id", "session_id", "round_id", "participant_id", "attempt_revision", "head_step_number",
                "tail_step_number", "status", "incorrect_final_submissions", "verified_finished_at", "created_at",
                "updated_at"), columns("player_attempts"));
        assertEquals(List.of("id", "attempt_id", "step_number", "parent_step_number", "client_action_id", "path",
                "bottleneck", "edits"), columns("augmentation_steps"));
        assertEquals(List.of("id", "attempt_id", "client_action_id", "command_type", "expected_revision",
                "resulting_revision", "command_payload", "reply_head_step_number", "final_status", "failed_part",
                "accepted_at"), columns("attempt_commands"));
        assertEquals(List.of(), strings("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = current_schema() AND table_name = 'final_submissions'
                """), "a final answer is one attempt_commands row");
        assertEquals(0, flyway.migrate().migrationsExecuted);
        assertTrue(flyway.validateWithResult().validationSuccessful);
    }

    /** Two moves and a wrong final answer: revision 3, head and tail at step 2, saved in one transaction. */
    @Test
    void savesAWholeAttemptInOneTransaction() throws SQLException {
        commitTogether(
                attemptSql(Map.of("attempt_revision", "3", "head_step_number", "2", "tail_step_number", "2",
                        "incorrect_final_submissions", "1")),
                commandSql(Map.of("client_action_id", "'00000000-0000-0000-0000-000000000001'",
                        "reply_head_step_number", "1")),
                stepSql(Map.of("client_action_id", "'00000000-0000-0000-0000-000000000001'")),
                commandSql(Map.of("client_action_id", "'00000000-0000-0000-0000-000000000002'",
                        "expected_revision", "1", "resulting_revision", "2", "reply_head_step_number", "2")),
                stepSql(Map.of("client_action_id", "'00000000-0000-0000-0000-000000000002'", "step_number", "2",
                        "parent_step_number", "1")),
                commandSql(Map.of("client_action_id", "'00000000-0000-0000-0000-000000000003'",
                        "command_type", "'SUBMIT_FINAL_ANSWER'", "expected_revision", "2", "resulting_revision", "3",
                        "command_payload", ANSWER, "final_status", "'SOLVING'", "failed_part", "'FLOW'")));

        assertEquals(2, number("SELECT count(*) FROM augmentation_steps"));
        assertEquals(3, number("SELECT count(*) FROM attempt_commands"));
    }

    @Test
    void aPlayerHasOneAttemptPerRound() throws SQLException {
        execute(attemptSql(Map.of()));

        rejects(UNIQUE_VIOLATION, "player_attempts_round_participant_unique", attemptSql(Map.of()));
        execute(attemptSql(Map.of("participant_id", String.valueOf(otherPlayer))));
    }

    @Test
    void theRoundAndThePlayerBelongToTheAttemptsGame() {
        rejects(FOREIGN_KEY_VIOLATION, "player_attempts_round_fk",
                attemptSql(Map.of("round_id", String.valueOf(otherRound))));
        rejects(FOREIGN_KEY_VIOLATION, "player_attempts_participant_fk",
                attemptSql(Map.of("participant_id", String.valueOf(otherGamesPlayer))));
    }

    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource("invalidAttempts")
    void refusesAnAttemptNoRealGameCanHave(String constraint, Map<String, String> changes) {
        rejects(CHECK_VIOLATION, constraint, attemptSql(changes));
    }

    static Stream<Arguments> invalidAttempts() {
        return Stream.of(
                Arguments.of("player_attempts_revision", Map.of("attempt_revision", "0")),
                Arguments.of("player_attempts_incorrect_final_submissions", Map.of("incorrect_final_submissions", "-1")),
                Arguments.of("player_attempts_status", Map.of("status", "'DNF'")),
                Arguments.of("player_attempts_finished_at", Map.of("verified_finished_at", "'2026-12-06T10:20:00Z'")),
                Arguments.of("player_attempts_finished_at", Map.of("status", "'VERIFIED_FINISHED'")),
                Arguments.of("player_attempts_head_needs_tail", Map.of("head_step_number", "1")),
                Arguments.of("player_attempts_updated_after_created", Map.of("updated_at", "'2026-12-06T09:59:59Z'")));
    }

    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource("invalidSteps")
    void refusesAStepNoRealHistoryCanHave(String constraint, Map<String, String> changes) throws SQLException {
        execute(attemptSql(Map.of()));
        execute(commandSql(Map.of()));

        rejects(CHECK_VIOLATION, constraint, stepSql(changes));
    }

    static Stream<Arguments> invalidSteps() {
        return Stream.of(
                Arguments.of("augmentation_steps_step_number", Map.of("step_number", "0")),
                Arguments.of("augmentation_steps_parent_earlier", Map.of("parent_step_number", "1")),
                Arguments.of("augmentation_steps_parent_earlier", Map.of("step_number", "2", "parent_step_number", "3")),
                Arguments.of("augmentation_steps_bottleneck", Map.of("bottleneck", "0")),
                Arguments.of("augmentation_steps_bottleneck", Map.of("bottleneck", "10000")),
                Arguments.of("augmentation_steps_path", Map.of("path", "'[]'")),
                Arguments.of("augmentation_steps_path", Map.of("path", "'{\"edge\": 1}'")),
                Arguments.of("augmentation_steps_edits", Map.of("edits", "'{}'")));
    }

    @Test
    void aStepNumberAndAnActionIdBelongToOneStep() throws SQLException {
        execute(attemptSql(Map.of()));
        execute(commandSql(Map.of()));
        execute(commandSql(Map.of("client_action_id", "'00000000-0000-0000-0000-000000000002'",
                "expected_revision", "1", "resulting_revision", "2")));
        execute(stepSql(Map.of()));

        rejects(UNIQUE_VIOLATION, "augmentation_steps_number_unique",
                stepSql(Map.of("client_action_id", "'00000000-0000-0000-0000-000000000002'")));
        rejects(UNIQUE_VIOLATION, "augmentation_steps_action_unique", stepSql(Map.of("step_number", "2")));
    }

    @Test
    void aStepFollowsAStoredStep() throws SQLException {
        execute(attemptSql(Map.of()));
        execute(commandSql(Map.of()));

        rejects(FOREIGN_KEY_VIOLATION, "augmentation_steps_parent_fk",
                stepSql(Map.of("step_number", "3", "parent_step_number", "2")));
    }

    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource("invalidCommands")
    void refusesACommandNoRealActionCanHave(String constraint, Map<String, String> changes) throws SQLException {
        execute(attemptSql(Map.of()));

        rejects(CHECK_VIOLATION, constraint, commandSql(changes));
    }

    static Stream<Arguments> invalidCommands() {
        return Stream.of(
                Arguments.of("attempt_commands_type", Map.of("command_type", "'SUBMIT'")),
                Arguments.of("attempt_commands_expected_revision",
                        Map.of("expected_revision", "-1", "resulting_revision", "0")),
                Arguments.of("attempt_commands_resulting_revision", Map.of("resulting_revision", "2")),
                Arguments.of("attempt_commands_payload", Map.of("command_type", "'UNDO'", "command_payload", "'{}'")),
                Arguments.of("attempt_commands_payload", Map.of("command_payload", "'{}'")),
                Arguments.of("attempt_commands_payload", Map.of("command_type", "'MOVE_TO_STEP'")),
                Arguments.of("attempt_commands_payload",
                        Map.of("command_type", "'MOVE_TO_STEP'", "command_payload", "'[1]'")),
                Arguments.of("attempt_commands_payload", finalAnswer(Map.of("command_payload", "NULL"))),
                Arguments.of("attempt_commands_reply", Map.of("final_status", "'SOLVING'")),
                Arguments.of("attempt_commands_reply", Map.of("failed_part", "'FLOW'")),
                Arguments.of("attempt_commands_reply", finalAnswer(Map.of("final_status", "NULL", "failed_part", "NULL"))),
                Arguments.of("attempt_commands_reply", finalAnswer(Map.of("reply_head_step_number", "1"))),
                Arguments.of("attempt_commands_final_status", finalAnswer(Map.of("final_status", "'TIMEOUT'"))),
                Arguments.of("attempt_commands_failed_part", finalAnswer(Map.of("failed_part", "'BOTTLENECK'"))),
                Arguments.of("attempt_commands_verdict", finalAnswer(Map.of("final_status", "'VERIFIED_FINISHED'"))),
                Arguments.of("attempt_commands_verdict", finalAnswer(Map.of("failed_part", "NULL"))));
    }

    @Test
    void anActionIdAndAResultingRevisionBelongToOneCommand() throws SQLException {
        execute(attemptSql(Map.of()));
        execute(commandSql(Map.of()));

        rejects(UNIQUE_VIOLATION, "attempt_commands_action_unique",
                commandSql(Map.of("expected_revision", "1", "resulting_revision", "2")));
        rejects(UNIQUE_VIOLATION, "attempt_commands_revision_unique",
                commandSql(Map.of("client_action_id", "'00000000-0000-0000-0000-000000000002'")));
    }

    @Test
    void theAttemptsHeadMustBeAStoredStepWhenItIsSaved() throws SQLException {
        rejectsAtCommit(FOREIGN_KEY_VIOLATION, "player_attempts_head_fk",
                attemptSql(Map.of("head_step_number", "1", "tail_step_number", "1")));
    }

    @Test
    void theAttemptsTailMustBeAStoredStepWhenItIsSaved() throws SQLException {
        rejectsAtCommit(FOREIGN_KEY_VIOLATION, "player_attempts_tail_fk",
                attemptSql(Map.of("tail_step_number", "1")));
    }

    @Test
    void aStepMustHaveTheCommandThatMadeIt() throws SQLException {
        execute(attemptSql(Map.of()));

        rejectsAtCommit(FOREIGN_KEY_VIOLATION, "augmentation_steps_command_fk", stepSql(Map.of()));
    }

    @Test
    void aReplyHeadMustBeAStoredStep() throws SQLException {
        execute(attemptSql(Map.of()));

        rejectsAtCommit(FOREIGN_KEY_VIOLATION, "attempt_commands_reply_head_fk",
                commandSql(Map.of("reply_head_step_number", "1")));
    }

    @Test
    void savedRowsAreNeverDeletedFromUnderAnAttempt() throws SQLException {
        commitTogether(
                attemptSql(Map.of("head_step_number", "1", "tail_step_number", "1")),
                commandSql(Map.of("reply_head_step_number", "1")),
                stepSql(Map.of()));

        rejects(RESTRICT_VIOLATION, "player_attempts_round_fk", "DELETE FROM session_rounds WHERE id = " + round);
        rejects(RESTRICT_VIOLATION, "player_attempts_participant_fk", "DELETE FROM participants WHERE id = " + player);
        rejects(RESTRICT_VIOLATION, "augmentation_steps_attempt_fk", "DELETE FROM player_attempts");
        rejects(RESTRICT_VIOLATION, "augmentation_steps_command_fk", "DELETE FROM attempt_commands");
    }

    // ---- inserts: a valid row with some columns replaced by SQL literals ----

    private String attemptSql(Map<String, String> changes) {
        var values = new LinkedHashMap<String, String>();
        values.put("session_id", String.valueOf(session));
        values.put("round_id", String.valueOf(round));
        values.put("participant_id", String.valueOf(player));
        values.put("attempt_revision", "1");
        values.put("head_step_number", "NULL");
        values.put("tail_step_number", "NULL");
        values.put("status", "'SOLVING'");
        values.put("incorrect_final_submissions", "0");
        values.put("verified_finished_at", "NULL");
        values.put("created_at", "'2026-12-06T10:00:00Z'");
        values.put("updated_at", "'2026-12-06T10:05:00Z'");
        values.putAll(changes);
        return insert("player_attempts", values);
    }

    /** A step of the first player's attempt; step 1 from Start, made by action ...0001. */
    private String stepSql(Map<String, String> changes) {
        var values = new LinkedHashMap<String, String>();
        values.put("attempt_id", attemptId());
        values.put("step_number", "1");
        values.put("parent_step_number", "NULL");
        values.put("client_action_id", "'00000000-0000-0000-0000-000000000001'");
        values.put("path", PATH);
        values.put("bottleneck", "1");
        values.put("edits", EDITS);
        values.putAll(changes);
        return insert("augmentation_steps", values);
    }

    /** An accepted Submit of the first player's attempt, revision 0 to 1, replying at Start. */
    private String commandSql(Map<String, String> changes) {
        var values = new LinkedHashMap<String, String>();
        values.put("attempt_id", attemptId());
        values.put("client_action_id", "'00000000-0000-0000-0000-000000000001'");
        values.put("command_type", "'SUBMIT_AUGMENTATION'");
        values.put("expected_revision", "0");
        values.put("resulting_revision", "1");
        values.put("command_payload", "NULL");
        values.put("reply_head_step_number", "NULL");
        values.put("final_status", "NULL");
        values.put("failed_part", "NULL");
        values.put("accepted_at", "'2026-12-06T10:01:00Z'");
        values.putAll(changes);
        return insert("attempt_commands", values);
    }

    /** A wrong final answer, with {@code changes} on top. */
    private static Map<String, String> finalAnswer(Map<String, String> changes) {
        var values = new LinkedHashMap<String, String>();
        values.put("command_type", "'SUBMIT_FINAL_ANSWER'");
        values.put("command_payload", ANSWER);
        values.put("final_status", "'SOLVING'");
        values.put("failed_part", "'FLOW'");
        values.putAll(changes);
        return values;
    }

    private String attemptId() {
        return "(SELECT id FROM player_attempts WHERE round_id = %d AND participant_id = %d)".formatted(round, player);
    }

    private static String insert(String table, Map<String, String> values) {
        return "INSERT INTO " + table + " (" + String.join(", ", values.keySet()) + ") VALUES ("
                + String.join(", ", values.values()) + ")";
    }

    private List<String> columns(String table) throws SQLException {
        return strings("""
                SELECT column_name FROM information_schema.columns
                WHERE table_schema = current_schema() AND table_name = '%s'
                ORDER BY ordinal_position
                """.formatted(table));
    }

    private long session(String code) throws SQLException {
        return number("""
                INSERT INTO game_sessions (host_user_id, join_code, title, difficulty, mode, penalties_enabled,
                                           spectating_enabled, state, launched_at)
                VALUES (42, '%s', 'Friday race', 'EASY', 'CHALLENGE', true, false, 'IN_ROUND', '2026-12-06T09:00:00Z')
                RETURNING id
                """.formatted(code));
    }

    private long round(long sessionId, long problemId) throws SQLException {
        return number("""
                INSERT INTO session_rounds (session_id, round_number, problem_id, time_limit_minutes, state)
                VALUES (%d, 1, %d, 5, 'ACTIVE') RETURNING id
                """.formatted(sessionId, problemId));
    }

    private long player(long sessionId, String nickname) throws SQLException {
        return number("""
                INSERT INTO participants (session_id, nickname, avatar, seat_token_digest, joined_at)
                VALUES (%d, '%s', 'STAR', '%064x', '2026-12-06T09:30:00Z') RETURNING id
                """.formatted(sessionId, nickname, nickname.hashCode() & 0xffffff));
    }
}
