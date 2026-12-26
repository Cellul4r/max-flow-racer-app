package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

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
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.JpaRoundAttemptsAdapter;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.results.EndedRounds;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.results.ScoreboardSource;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.AttemptSummary;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.PlayerRoundResult;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundResults;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;
import io.github.cellul4r.max_flow_racer.support.TestAccounts;

/**
 * Integration test against PostgreSQL: the results pages read a game and the
 * attempts of its ended rounds, and work out the same points that ending the
 * round stored. Rows are inserted with SQL; rounds end through the real
 * {@link JpaRoundEndingAdapter}. Each call commits on its own.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import({ JpaGameResultsAdapter.class, JpaRoundEndingAdapter.class, JpaRoundAttemptsAdapter.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaGameResultsAdapterTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final long HOST = 42;
    private static final Instant WHISTLE = Instant.parse("2026-12-07T10:00:00Z");
    private static final Instant GO = WHISTLE.plusSeconds(5);

    @Autowired
    private JpaGameResultsAdapter adapter;

    @Autowired
    private JpaRoundEndingAdapter endings;

    @Autowired
    private JdbcTemplate jdbc;

    private long problem;
    private long game;
    private long alex;
    private long sam;
    private long kim;

    /** A two-round Challenge game (5 and 10 minutes, penalties on) with Alex, Sam, and Kim in the lobby. */
    @BeforeEach
    void insertAGame() {
        TestAccounts.withIds(jdbc, HOST);
        problem = jdbc.queryForObject("""
                INSERT INTO graph_problems (owner_user_id, difficulty, generation_seed, generator_version,
                                            reference_max_flow)
                VALUES (42, 'EASY', 1, 'v1', 5) RETURNING id
                """, Long.class);
        game = jdbc.queryForObject("""
                INSERT INTO game_sessions (host_user_id, join_code, title, difficulty, mode, penalties_enabled,
                                           spectating_enabled, state, launched_at)
                VALUES (?, '482915', 'Friday race', 'EASY', 'CHALLENGE', true, false, 'LOBBY',
                        '2026-12-06T09:00:00Z')
                RETURNING id
                """, Long.class, HOST);
        for (int n = 1; n <= 2; n++) {
            jdbc.update("""
                    INSERT INTO session_rounds (session_id, round_number, problem_id, time_limit_minutes, state)
                    VALUES (?, ?, ?, ?, 'PENDING')
                    """, game, n, problem, 5 * n);
        }
        alex = player("Alex", 1);
        sam = player("Sam", 2);
        kim = player("Kim", 3);
    }

    @AfterEach
    void deleteAllRows() {
        jdbc.execute("""
                TRUNCATE player_attempts, participants, session_rounds, game_sessions, graph_problems
                RESTART IDENTITY CASCADE
                """);
    }

    @Test
    void aGameInTheLobbyHasNoEndedRounds() {
        EndedRounds filed = adapter.findEndedRounds(game).orElseThrow();

        assertEquals(SessionState.LOBBY, filed.game().state());
        assertEquals(Map.of(), filed.attemptsByRound());
    }

    @Test
    void aMissingGameIsEmpty() {
        assertEquals(Optional.empty(), adapter.findEndedRounds(game + 100));
    }

    @Test
    void onlyEndedRoundsAreLoadedWithTheirClosedAttempts() {
        start(1);
        attempt(1, alex, "VERIFIED_FINISHED", 1, GO.plusSeconds(60));
        attempt(1, sam, "SOLVING", 2, null);
        endings.endByHost(game, HOST, 1, GO.plusSeconds(120));
        start(2);
        attempt(2, kim, "SOLVING", 0, null);

        EndedRounds filed = adapter.findEndedRounds(game).orElseThrow();

        assertEquals(SessionState.IN_ROUND, filed.game().state());
        assertEquals(Set.of(1), filed.attemptsByRound().keySet());
        assertEquals(Set.of(
                new AttemptSummary(alex, AttemptStatus.VERIFIED_FINISHED, 1, Optional.of(GO.plusSeconds(60))),
                new AttemptSummary(sam, AttemptStatus.ENDED_BY_HOST, 2, Optional.empty())),
                Set.copyOf(filed.attemptsByRound().get(1)));
    }

    @Test
    void theWorkedOutPointsEqualThePointsStoredWhenTheRoundEnded() {
        start(1);
        attempt(1, alex, "VERIFIED_FINISHED", 1, GO.plusSeconds(60));
        attempt(1, sam, "VERIFIED_FINISHED", 0, GO.plusMillis(137_250));
        attempt(1, kim, "SOLVING", 3, null);
        endings.endByHost(game, HOST, 1, GO.plusSeconds(200));

        EndedRounds filed = adapter.findEndedRounds(game).orElseThrow();
        SessionRound round1 = filed.game().rounds().get(0);
        RoundResults results = filed.resultsOf(round1, List.of(alex, sam, kim));

        assertEquals(3, results.rows().size());
        for (PlayerRoundResult line : results.rows()) {
            assertEquals(storedPoints(1, line.participantId()), line.points(),
                    "Player " + line.participantId() + "'s points");
        }
        assertTrue(results.rows().get(0).points() > 0);
    }

    /** LS-6d: the live board reads the round asked for even while it runs, with the ended rounds for the totals. */
    @Test
    void theScoreboardReadsARunningRoundsAttemptsAndTheEndedRounds() {
        start(1);
        attempt(1, alex, "VERIFIED_FINISHED", 0, GO.plusSeconds(60));
        endings.endByHost(game, HOST, 1, GO.plusSeconds(120));
        start(2);
        attempt(2, kim, "VERIFIED_FINISHED", 1, GO.plusSeconds(30));
        attempt(2, sam, "SOLVING", 0, null);

        ScoreboardSource source = adapter.findScoreboard(game, 2).orElseThrow();

        assertEquals(Set.of(1), source.filed().attemptsByRound().keySet());
        assertEquals(Set.of(
                new AttemptSummary(kim, AttemptStatus.VERIFIED_FINISHED, 1, Optional.of(GO.plusSeconds(30))),
                new AttemptSummary(sam, AttemptStatus.SOLVING, 0, Optional.empty())),
                Set.copyOf(source.roundAttempts()));
    }

    @Test
    void aRoundNotStartedOrMissingHasNoAttemptsAndAMissingGameIsEmpty() {
        assertEquals(List.of(), adapter.findScoreboard(game, 1).orElseThrow().roundAttempts());
        assertEquals(List.of(), adapter.findScoreboard(game, 7).orElseThrow().roundAttempts());
        assertEquals(Optional.empty(), adapter.findScoreboard(game + 100, 1));
    }

    private long player(String nickname, int seat) {
        return jdbc.queryForObject("""
                INSERT INTO participants (session_id, nickname, avatar, seat_token_digest, joined_at)
                VALUES (?, ?, 'STAR', ?, ?) RETURNING id
                """, Long.class, game, nickname, "%064x".formatted(seat),
                Timestamp.from(Instant.parse("2026-12-06T09:30:00Z").plusSeconds(seat)));
    }

    private void start(int roundNumber) {
        jdbc.update("""
                UPDATE session_rounds
                SET state = 'COUNTDOWN', countdown_started_at = ?, started_at = ?,
                    deadline_at = CAST(? AS timestamptz) + time_limit_minutes * INTERVAL '1 minute'
                WHERE session_id = ? AND round_number = ?
                """, Timestamp.from(WHISTLE), Timestamp.from(GO), Timestamp.from(GO), game, roundNumber);
        jdbc.update("UPDATE game_sessions SET state = 'IN_ROUND' WHERE id = ?", game);
    }

    private void attempt(int roundNumber, long player, String status, int incorrectFinals, Instant finishedAt) {
        jdbc.update("""
                INSERT INTO player_attempts (session_id, round_id, participant_id, attempt_revision, status,
                                             incorrect_final_submissions, verified_finished_at, created_at,
                                             updated_at)
                SELECT session_id, id, ?, 1, ?, ?, ?, ?, ? FROM session_rounds
                WHERE session_id = ? AND round_number = ?
                """, player, status, incorrectFinals, finishedAt == null ? null : Timestamp.from(finishedAt),
                Timestamp.from(GO), Timestamp.from(GO), game, roundNumber);
    }

    private int storedPoints(int roundNumber, long player) {
        return jdbc.queryForObject("""
                SELECT a.completion_points FROM player_attempts a JOIN session_rounds r ON r.id = a.round_id
                WHERE r.session_id = ? AND r.round_number = ? AND a.participant_id = ?
                """, Integer.class, game, roundNumber, player);
    }
}
