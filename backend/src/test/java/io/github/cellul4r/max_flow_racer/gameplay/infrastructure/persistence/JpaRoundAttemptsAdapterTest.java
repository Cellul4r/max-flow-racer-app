package io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.AttemptClosing;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptProgress;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.support.TestAccounts;

/**
 * Integration test against PostgreSQL. The class is not transactional; each
 * call runs in a transaction the test opens, as live-session's end-round
 * transaction does. Games, rounds, players, and attempts are inserted with SQL.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(JpaRoundAttemptsAdapter.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaRoundAttemptsAdapterTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final Instant CREATED = Instant.parse("2026-12-07T10:00:10Z");
    private static final Instant FINISHED = Instant.parse("2026-12-07T10:02:05Z");
    private static final Instant END = Instant.parse("2026-12-07T10:03:00Z");

    @Autowired
    private JpaRoundAttemptsAdapter adapter;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private long round;
    private long otherRound;
    private long alex;
    private long sam;
    private long kim;

    /** One game with rounds 1 and 2, and players Alex, Sam, and Kim. */
    @BeforeEach
    void insertAGame() {
        TestAccounts.withIds(jdbc, 42);
        long problem = jdbc.queryForObject("""
                INSERT INTO graph_problems (owner_user_id, difficulty, generation_seed, generator_version,
                                            reference_max_flow)
                VALUES (42, 'EASY', 1, 'v1', 5) RETURNING id
                """, Long.class);
        long game = jdbc.queryForObject("""
                INSERT INTO game_sessions (host_user_id, join_code, title, difficulty, mode, penalties_enabled,
                                           spectating_enabled, state, launched_at)
                VALUES (42, '482915', 'Friday race', 'EASY', 'CHALLENGE', true, false, 'IN_ROUND',
                        '2026-12-07T09:00:00Z')
                RETURNING id
                """, Long.class);
        round = round(game, 1, problem);
        otherRound = round(game, 2, problem);
        alex = player(game, "Alex", 1);
        sam = player(game, "Sam", 2);
        kim = player(game, "Kim", 3);
    }

    @AfterEach
    void deleteAllRows() {
        jdbc.execute("""
                TRUNCATE attempt_commands, augmentation_steps, player_attempts, participants, session_rounds,
                         game_sessions, graph_problems RESTART IDENTITY CASCADE
                """);
    }

    @Test
    void eachPlayersProgressIsReadFromThatRoundOnly() {
        attempt(round, alex, 3, AttemptStatus.SOLVING, 1, null);
        attempt(round, sam, 5, AttemptStatus.VERIFIED_FINISHED, 2, FINISHED);
        attempt(otherRound, kim, 1, AttemptStatus.SOLVING, 0, null);

        Map<Long, AttemptProgress> progress = inTransaction(() -> adapter.progressInRound(round));

        assertEquals(Map.of(
                alex, new AttemptProgress(3, AttemptStatus.SOLVING, 1, Optional.empty()),
                sam, new AttemptProgress(5, AttemptStatus.VERIFIED_FINISHED, 2, Optional.of(FINISHED))), progress);
    }

    @Test
    void closingWritesEachStatusAndPointsInOneGoAndKeepsTheRevisionAndTheFinish() {
        attempt(round, alex, 3, AttemptStatus.SOLVING, 1, null);
        attempt(round, sam, 5, AttemptStatus.VERIFIED_FINISHED, 2, FINISHED);
        attempt(otherRound, alex, 2, AttemptStatus.SOLVING, 0, null);

        inTransaction(() -> adapter.close(round, List.of(
                new AttemptClosing(alex, AttemptStatus.ENDED_BY_HOST, 0),
                new AttemptClosing(sam, AttemptStatus.VERIFIED_FINISHED, 700)), END));

        assertEquals("ENDED_BY_HOST 0 3 null " + END, row(round, alex));
        assertEquals("VERIFIED_FINISHED 700 5 " + FINISHED + " " + END, row(round, sam));
        assertEquals("SOLVING null 2 null " + CREATED, row(otherRound, alex), "another round is untouched");
    }

    @Test
    void anAttemptAlreadyClosedTheSameWayMayBeClosedAgain() {
        attempt(round, alex, 3, AttemptStatus.TIMEOUT, 0, null);

        inTransaction(() -> adapter.close(round, List.of(new AttemptClosing(alex, AttemptStatus.TIMEOUT, 0)), END));

        assertEquals("TIMEOUT 0 3 null " + END, row(round, alex));
    }

    @Test
    void closingAMissingAttemptFailsAndWritesNothing() {
        attempt(round, alex, 3, AttemptStatus.SOLVING, 1, null);

        assertThrows(IllegalStateException.class, () -> inTransaction(() -> adapter.close(round, List.of(
                new AttemptClosing(alex, AttemptStatus.TIMEOUT, 0),
                new AttemptClosing(kim, AttemptStatus.TIMEOUT, 0)), END)));

        assertEquals("SOLVING null 3 null " + CREATED, row(round, alex));
    }

    @Test
    void anAttemptClosedAnotherWayIsNotClosedAgain() {
        attempt(round, alex, 3, AttemptStatus.TIMEOUT, 0, null);

        assertThrows(IllegalStateException.class, () -> inTransaction(() -> adapter.close(round, List.of(
                new AttemptClosing(alex, AttemptStatus.ENDED_BY_HOST, 0)), END)));

        assertEquals("TIMEOUT 0 3 null " + CREATED, row(round, alex));
    }

    @Test
    void bothMethodsNeedTheCallersTransaction() {
        assertThrows(IllegalTransactionStateException.class, () -> adapter.progressInRound(round));
        assertThrows(IllegalTransactionStateException.class, () -> adapter.close(round, List.of(), END));
    }

    private <T> T inTransaction(Supplier<T> work) {
        return new TransactionTemplate(transactionManager).execute(status -> work.get());
    }

    private void inTransaction(Runnable work) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> work.run());
    }

    private long round(long game, int number, long problem) {
        return jdbc.queryForObject("""
                INSERT INTO session_rounds (session_id, round_number, problem_id, time_limit_minutes, state,
                                            countdown_started_at, started_at, deadline_at)
                VALUES (?, ?, ?, 5, 'ACTIVE', '2026-12-07T10:00:00Z', '2026-12-07T10:00:05Z', '2026-12-07T10:05:05Z')
                RETURNING id
                """, Long.class, game, number, problem);
    }

    private long player(long game, String nickname, int seat) {
        return jdbc.queryForObject("""
                INSERT INTO participants (session_id, nickname, avatar, seat_token_digest, joined_at)
                VALUES (?, ?, 'STAR', ?, '2026-12-07T09:30:00Z') RETURNING id
                """, Long.class, game, nickname, "%064x".formatted(seat));
    }

    /** An attempt row at the Start of its history; a closed one starts with no points, as before LS-4f. */
    private void attempt(long roundId, long player, long revision, AttemptStatus status, int incorrectFinals,
            Instant finishedAt) {
        jdbc.update("""
                INSERT INTO player_attempts (session_id, round_id, participant_id, attempt_revision, status,
                                             incorrect_final_submissions, verified_finished_at, created_at,
                                             updated_at, completion_points)
                SELECT session_id, id, ?, ?, ?, ?, ?, ?, ?, ? FROM session_rounds WHERE id = ?
                """, player, revision, status.name(), incorrectFinals,
                finishedAt == null ? null : Timestamp.from(finishedAt), Timestamp.from(CREATED),
                Timestamp.from(CREATED), status == AttemptStatus.SOLVING || status == AttemptStatus.VERIFIED_FINISHED
                        ? null : 0, roundId);
    }

    /** Status, points, revision, finish, and last change. */
    private String row(long roundId, long player) {
        return jdbc.queryForObject("""
                SELECT status, completion_points, attempt_revision, verified_finished_at, updated_at
                FROM player_attempts WHERE round_id = ? AND participant_id = ?
                """, (rows, n) -> rows.getString(1) + " " + rows.getObject(2) + " " + rows.getLong(3) + " "
                + instantOrNull(rows.getTimestamp(4)) + " " + rows.getTimestamp(5).toInstant(), roundId, player);
    }

    private static Instant instantOrNull(Timestamp time) {
        return time == null ? null : time.toInstant();
    }
}
