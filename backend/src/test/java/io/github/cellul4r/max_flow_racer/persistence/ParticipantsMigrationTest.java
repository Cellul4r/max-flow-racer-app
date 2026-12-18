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
 * V3: players' seats in a session's lobby (LIVE-SESSION LS-2), checked in plain
 * SQL against the migrations up to V3.
 */
class ParticipantsMigrationTest extends MigrationTestSupport {
    private static final String CHECK_VIOLATION = "23514";
    private static final String UNIQUE_VIOLATION = "23505";
    private static final String FOREIGN_KEY_VIOLATION = "23503";
    /** ON DELETE RESTRICT reports its own state, not the generic foreign-key one. */
    private static final String RESTRICT_VIOLATION = "23001";
    private static final String NOT_NULL_VIOLATION = "23502";

    private long session;
    private long otherSession;

    @BeforeEach
    void migrateWithTwoSessions() throws SQLException {
        assertEquals(3, migrateIsolatedSchema("3"));
        session = sessionWithCode("482915");
        otherSession = sessionWithCode("777777");
    }

    @Test
    void migratesToVersion3WithTheParticipantsTableAndIndexes() throws SQLException {
        assertEquals("3", flyway.info().current().getVersion().toString());
        assertEquals(List.of("id", "session_id", "nickname", "avatar", "seat_token_digest", "joined_at", "removed_at"),
                strings("""
                        SELECT column_name FROM information_schema.columns
                        WHERE table_schema = current_schema() AND table_name = 'participants'
                        ORDER BY ordinal_position
                        """));
        assertEquals(List.of("participants_active_nickname_unique", "participants_seat_token_digest_unique",
                        "participants_session_idx"),
                strings("""
                        SELECT indexname FROM pg_indexes
                        WHERE schemaname = current_schema() AND tablename = 'participants'
                        AND indexname <> 'participants_pkey'
                        ORDER BY indexname
                        """));
        assertEquals(0, flyway.migrate().migrationsExecuted);
        assertTrue(flyway.validateWithResult().validationSuccessful);
    }

    @Test
    void savesAValidSeatWithoutARemovalTime() throws SQLException {
        long id = participant(Map.of());

        assertEquals(1, number("SELECT count(*) FROM participants WHERE id = " + id + " AND removed_at IS NULL"));
    }

    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource("checkViolations")
    void rejectsInvalidSeatValues(String constraint, Map<String, String> changes) {
        rejects(CHECK_VIOLATION, constraint, participantSql(session, changes));
    }

    static Stream<Arguments> checkViolations() {
        return Stream.of(
                Arguments.of("participants_nickname", Map.of("nickname", "''")),
                Arguments.of("participants_nickname", Map.of("nickname", "'   '")),
                Arguments.of("participants_nickname", Map.of("nickname", "' Alex'")),
                Arguments.of("participants_nickname", Map.of("nickname", "'Alex '")),
                Arguments.of("participants_nickname", Map.of("nickname", "'" + "a".repeat(16) + "'")),
                Arguments.of("participants_avatar", Map.of("avatar", "'BANANA'")),
                Arguments.of("participants_avatar", Map.of("avatar", "'star'")),
                Arguments.of("participants_seat_token_digest", Map.of("seat_token_digest", "'" + "A".repeat(64) + "'")),
                Arguments.of("participants_seat_token_digest", Map.of("seat_token_digest", "'" + "a".repeat(63) + "'")),
                Arguments.of("participants_seat_token_digest", Map.of("seat_token_digest", "'" + "g".repeat(64) + "'")),
                Arguments.of("participants_removed_after_joined",
                        Map.of("joined_at", "'2026-12-03T10:15:30Z'", "removed_at", "'2026-12-03T10:15:29Z'")));
    }

    /** Postgres counts characters like Java's code points, so an emoji is one character on both sides. */
    @Test
    void acceptsFifteenCharactersEvenWhenTheyAreEmoji() throws SQLException {
        participant(Map.of("nickname", "'" + "😀".repeat(15) + "'"));
        participant(Map.of("nickname", "'" + "a".repeat(15) + "'"));

        assertEquals(2, number("SELECT count(*) FROM participants"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "session_id", "nickname", "avatar", "seat_token_digest", "joined_at" })
    void requiresEveryColumnExceptTheRemovalTime(String column) {
        rejects(NOT_NULL_VIOLATION, null, participantSql(session, Map.of(column, "NULL")));
    }

    @Test
    void aSeatTokenDigestBelongsToOneSeat() throws SQLException {
        String digest = "'" + "a".repeat(64) + "'";
        participant(Map.of("seat_token_digest", digest));

        rejects(UNIQUE_VIOLATION, "participants_seat_token_digest_unique",
                participantSql(otherSession, Map.of("seat_token_digest", digest)));
    }

    @Test
    void aNicknameIsUniqueAmongTheSessionsActivePlayersIgnoringCase() throws SQLException {
        participant(Map.of("nickname", "'Alex'"));

        rejects(UNIQUE_VIOLATION, "participants_active_nickname_unique",
                participantSql(session, Map.of("nickname", "'aLEX'")));
    }

    @Test
    void theSameNicknameIsFreeInAnotherSessionAndAfterRemoval() throws SQLException {
        long alex = participant(Map.of("nickname", "'Alex'"));
        execute(participantSql(otherSession, Map.of("nickname", "'Alex'")));

        execute("UPDATE participants SET removed_at = '2026-12-03T10:20:00Z' WHERE id = " + alex);
        execute(participantSql(session, Map.of("nickname", "'ALEX'")));

        assertEquals(3, number("SELECT count(*) FROM participants WHERE lower(nickname) = 'alex'"));
    }

    @Test
    void theSessionMustExist() {
        rejects(FOREIGN_KEY_VIOLATION, "participants_session_fk", participantSql(999, Map.of()));
    }

    @Test
    void aSessionWithPlayersIsNeverDeletedByCascade() throws SQLException {
        participant(Map.of());

        rejects(RESTRICT_VIOLATION, "participants_session_fk", "DELETE FROM game_sessions WHERE id = " + session);
    }

    private long sessionWithCode(String code) throws SQLException {
        return number("""
                INSERT INTO game_sessions (host_user_id, join_code, title, difficulty, mode, penalties_enabled,
                                           spectating_enabled, state, launched_at)
                VALUES (42, '%s', 'Friday race', 'EASY', 'CHALLENGE', true, false, 'LOBBY', '2026-12-03T10:00:00Z')
                RETURNING id
                """.formatted(code));
    }

    /** Inserts a valid seat in the first session with {@code changes} applied and returns its generated ID. */
    private long participant(Map<String, String> changes) throws SQLException {
        return number(participantSql(session, changes) + " RETURNING id");
    }

    /** A valid seat insert, with some columns replaced by SQL literals. */
    private static String participantSql(long sessionId, Map<String, String> changes) {
        var values = new LinkedHashMap<String, String>();
        values.put("session_id", String.valueOf(sessionId));
        values.put("nickname", "'" + nextNickname() + "'");
        values.put("avatar", "'STAR'");
        values.put("seat_token_digest", "'" + nextDigest() + "'");
        values.put("joined_at", "'2026-12-03T10:15:30Z'");
        values.put("removed_at", "NULL");
        values.putAll(changes);
        return "INSERT INTO participants (" + String.join(", ", values.keySet()) + ") VALUES ("
                + values.values().stream().collect(Collectors.joining(", ")) + ")";
    }

    private static int seats = 0;

    /** A different nickname for each insert, so tests collide only on purpose. */
    private static String nextNickname() {
        return "Player " + ++seats;
    }

    /** A different digest for each insert, so tests collide only on purpose. */
    private static String nextDigest() {
        return "%064x".formatted(++seats);
    }
}
