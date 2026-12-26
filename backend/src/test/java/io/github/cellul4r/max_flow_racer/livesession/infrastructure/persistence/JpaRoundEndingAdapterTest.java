package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.JpaRoundAttemptsAdapter;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.EndedGame;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.RoundControlResult;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.RoundPlace;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameClosing;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundControlRefusal;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.gameplay.JpaRoundDoorAdapter;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.GameSessionJpaRepository;
import io.github.cellul4r.max_flow_racer.support.TestAccounts;

/**
 * Integration test against PostgreSQL. The class is not transactional, so
 * every adapter call runs and commits in its own transaction, as in
 * production. Games, rounds, players, and attempts are inserted with SQL; the
 * attempts are read and closed through gameplay's real adapter, and a save in
 * progress goes through the real round door.
 *
 * <p>Round 1 of the main game counts down from {@link #WHISTLE}, opens at
 * {@link #GO}, and runs 5 minutes, to {@link #DEADLINE}; round 2 runs 10.
 * The game has penalties on.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import({ JpaRoundEndingAdapter.class, JpaRoundAttemptsAdapter.class, JpaRoundDoorAdapter.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaRoundEndingAdapterTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final long HOST = 42;
    private static final long OTHER_HOST = 43;
    private static final String PIN = "482915";
    private static final Instant WHISTLE = Instant.parse("2026-12-07T10:00:00Z");
    private static final Instant GO = WHISTLE.plusSeconds(5);
    private static final Instant DEADLINE = GO.plusSeconds(300);

    @Autowired
    private JpaRoundEndingAdapter adapter;

    @Autowired
    private JpaRoundDoorAdapter roundDoor;

    @Autowired
    private GameSessionJpaRepository sessions;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private long problem;
    private long game;
    private long round1;
    private long alex;
    private long sam;
    private long kim;

    /** A two-round game with Alex, Sam, and Kim, whose round 1 is running. */
    @BeforeEach
    void insertARunningGame() {
        TestAccounts.withIds(jdbc, HOST);
        problem = jdbc.queryForObject("""
                INSERT INTO graph_problems (owner_user_id, difficulty, generation_seed, generator_version,
                                            reference_max_flow)
                VALUES (42, 'EASY', 1, 'v1', 5) RETURNING id
                """, Long.class);
        game = game(PIN, 5, 10);
        alex = player(game, "Alex", 1);
        sam = player(game, "Sam", 2);
        kim = player(game, "Kim", 3);
        start(game, 1, WHISTLE);
        round1 = roundId(game, 1);
    }

    @AfterEach
    void deleteAllRows() {
        jdbc.execute("""
                TRUNCATE player_attempts, participants, session_rounds, game_sessions, graph_problems
                RESTART IDENTITY CASCADE
                """);
    }

    @Test
    void theHostEndsARunningRoundAndEveryAttemptIsClosedAndScored() {
        attempt(round1, alex, "VERIFIED_FINISHED", 1, GO.plusSeconds(60));
        attempt(round1, sam, "SOLVING", 0, null);

        GameSession ended = done(adapter.endByHost(game, HOST, 1, GO.plusSeconds(120)));

        assertEquals(SessionState.BETWEEN_ROUNDS, ended.state());
        assertEquals("ENDED HOST " + GO.plusSeconds(120), round(game, 1));
        assertEquals("PENDING null null", round(game, 2));
        assertEquals("BETWEEN_ROUNDS null", game(game));
        // 240 of 300 seconds left is 800 points, less 50 for one wrong final answer.
        assertEquals("VERIFIED_FINISHED 750", attempt(round1, alex));
        assertEquals("ENDED_BY_HOST 0", attempt(round1, sam));
        assertEquals(2, count("player_attempts"), "Kim never acted, so has no attempt to close");
    }

    @Test
    void theHostMayEndARoundDuringItsCountdown() {
        GameSession ended = done(adapter.endByHost(game, HOST, 1, WHISTLE.plusSeconds(2)));

        assertEquals(SessionState.BETWEEN_ROUNDS, ended.state());
        assertEquals("ENDED HOST " + WHISTLE.plusSeconds(2), round(game, 1));
    }

    @Test
    void endingTheLastRoundFinishesTheGameAndFreesItsCode() {
        long oneRound = game("111111", 5);
        player(oneRound, "Lee", 4);
        start(oneRound, 1, WHISTLE);

        GameSession finished = done(adapter.endByHost(oneRound, HOST, 1, GO.plusSeconds(30)));

        assertEquals(SessionState.FINISHED, finished.state());
        assertEquals("FINISHED " + GO.plusSeconds(30), game(oneRound));
        assertFalse(sessions.existsByJoinCodeAndStateNot("111111", SessionState.FINISHED));
    }

    /** The host pressed after the deadline: the round was already over, so time ran out at the deadline. */
    @Test
    void anEndAfterTheDeadlineIsTimeUpAndTheUnfinishedTimeOut() {
        attempt(round1, sam, "SOLVING", 0, null);

        done(adapter.endByHost(game, HOST, 1, DEADLINE.plusSeconds(30)));

        assertEquals("ENDED TIME_UP " + DEADLINE, round(game, 1));
        assertEquals("TIMEOUT 0", attempt(round1, sam));
    }

    @Test
    void aRefusedEndChangesNothing() {
        attempt(round1, sam, "SOLVING", 0, null);

        assertEquals(new RoundControlResult.Refused(RoundControlRefusal.ROUND_NOT_STARTED),
                adapter.endByHost(game, HOST, 2, GO));
        assertEquals(new RoundControlResult.Refused(RoundControlRefusal.NO_SUCH_ROUND),
                adapter.endByHost(game, HOST, 9, GO));
        assertEquals(new RoundControlResult.NoSession(), adapter.endByHost(game, OTHER_HOST, 1, GO));
        assertEquals(new RoundControlResult.NoSession(), adapter.endByHost(game + 100, HOST, 1, GO));

        assertEquals("COUNTDOWN null null", round(game, 1));
        assertEquals("IN_ROUND null", game(game));
        assertEquals("SOLVING null", attempt(round1, sam));
    }

    @Test
    void aRoundEndsOnlyOnce() {
        attempt(round1, sam, "SOLVING", 0, null);
        done(adapter.endByHost(game, HOST, 1, GO.plusSeconds(60)));

        assertEquals(new RoundControlResult.Refused(RoundControlRefusal.ROUND_ALREADY_ENDED),
                adapter.endByHost(game, HOST, 1, GO.plusSeconds(61)));
        assertFalse(adapter.endIfOverdue(game, 1, DEADLINE.plusSeconds(1)));

        assertEquals("ENDED HOST " + GO.plusSeconds(60), round(game, 1));
        assertEquals("ENDED_BY_HOST 0", attempt(round1, sam));
    }

    /**
     * The job lists running rounds past their deadline, earliest first, also
     * ones that ran out long ago while the server was down; rounds still open
     * or already ended are not listed.
     */
    @Test
    void theJobFindsEveryRunningRoundPastItsDeadline() {
        long longAgo = game("111111", 5);
        player(longAgo, "Lee", 4);
        start(longAgo, 1, WHISTLE.minusSeconds(86_400));
        long stillOpen = game("222222", 5);
        player(stillOpen, "Max", 5);
        start(stillOpen, 1, WHISTLE.plusSeconds(60));
        long ended = game("333333", 5, 5);
        player(ended, "Ned", 6);
        start(ended, 1, WHISTLE.minusSeconds(3_600));
        done(adapter.endByHost(ended, HOST, 1, WHISTLE.minusSeconds(3_500)));

        assertEquals(List.of(new RoundPlace(longAgo, 1), new RoundPlace(game, 1)),
                adapter.findOverdueRounds(DEADLINE.plusSeconds(1)));
        assertEquals(List.of(new RoundPlace(longAgo, 1), new RoundPlace(game, 1)), adapter.findOverdueRounds(DEADLINE),
                "the deadline itself is already too late");
        assertEquals(List.of(new RoundPlace(longAgo, 1)), adapter.findOverdueRounds(DEADLINE.minusMillis(1)));
    }

    @Test
    void theJobEndsAnOverdueRoundAsTimeUpOnce() {
        attempt(round1, alex, "VERIFIED_FINISHED", 0, GO.plusSeconds(150));
        attempt(round1, sam, "SOLVING", 0, null);

        assertFalse(adapter.endIfOverdue(game, 1, DEADLINE.minusMillis(1)));
        assertTrue(adapter.endIfOverdue(game, 1, DEADLINE.plusSeconds(2)));
        assertFalse(adapter.endIfOverdue(game, 1, DEADLINE.plusSeconds(3)));

        assertEquals("ENDED TIME_UP " + DEADLINE, round(game, 1));
        assertEquals("BETWEEN_ROUNDS null", game(game));
        assertEquals("VERIFIED_FINISHED 500", attempt(round1, alex));
        assertEquals("TIMEOUT 0", attempt(round1, sam));
    }

    @Test
    void theJobIgnoresAMissingGameOrRound() {
        assertFalse(adapter.endIfOverdue(game + 100, 1, DEADLINE));
        assertFalse(adapter.endIfOverdue(game, 9, DEADLINE));
    }

    @Test
    void theJobSavesActiveOnceTheCountdownIsOver() {
        long later = game("111111", 5);
        player(later, "Lee", 4);
        start(later, 1, GO);

        assertEquals(1, adapter.activateStartedRounds(GO));
        assertEquals(0, adapter.activateStartedRounds(GO.plusSeconds(1)));

        assertEquals("ACTIVE null null", round(game, 1));
        assertEquals("COUNTDOWN null null", round(later, 1));
    }

    @Test
    void theRoundRunsOnWhileSomeoneHasNotFinished() {
        attempt(round1, alex, "VERIFIED_FINISHED", 0, GO.plusSeconds(60));
        attempt(round1, sam, "VERIFIED_FINISHED", 0, GO.plusSeconds(90));

        assertEquals(Optional.empty(), adapter.endIfAllFinished(round1, GO.plusSeconds(100)),
                "Kim has no attempt yet");

        attempt(round1, kim, "SOLVING", 0, null);
        assertEquals(Optional.empty(), adapter.endIfAllFinished(round1, GO.plusSeconds(100)),
                "Kim is still solving");
        assertEquals("COUNTDOWN null null", round(game, 1));
        assertEquals("VERIFIED_FINISHED null", attempt(round1, alex));
    }

    @Test
    void theLastFinishEndsTheRoundAndScoresEveryone() {
        attempt(round1, alex, "VERIFIED_FINISHED", 0, GO.plusSeconds(60));
        attempt(round1, sam, "VERIFIED_FINISHED", 2, GO.plusSeconds(90));
        attempt(round1, kim, "VERIFIED_FINISHED", 0, GO.plusSeconds(150));

        assertEquals(Optional.of(new RoundPlace(game, 1)), adapter.endIfAllFinished(round1, GO.plusSeconds(151)));
        assertEquals(Optional.empty(), adapter.endIfAllFinished(round1, GO.plusSeconds(152)), "already ended");

        assertEquals("ENDED ALL_FINISHED " + GO.plusSeconds(151), round(game, 1));
        assertEquals("VERIFIED_FINISHED 800", attempt(round1, alex));
        assertEquals("VERIFIED_FINISHED 600", attempt(round1, sam));
        assertEquals("VERIFIED_FINISHED 500", attempt(round1, kim));
    }

    /** LS-6d: gameplay knows a round by its database ID; the scoreboard needs its game and number. */
    @Test
    void findsARoundsPlaceByItsId() {
        assertEquals(Optional.of(new RoundPlace(game, 1)), adapter.findPlace(round1));
        assertEquals(Optional.of(new RoundPlace(game, 2)), adapter.findPlace(roundId(game, 2)));
        assertEquals(Optional.empty(), adapter.findPlace(round1 + 100));
    }

    @Test
    void aRoundThatDoesNotExistOrHasNotStartedIsNotFinished() {
        assertEquals(Optional.empty(), adapter.endIfAllFinished(round1 + 100, GO));
        assertEquals(Optional.empty(), adapter.endIfAllFinished(roundId(game, 2), GO));
    }

    /** The host's click comes first; the job then finds the round ended and changes nothing. */
    @Test
    void theJobWaitingBehindTheHostsEndChangesNothing() throws Exception {
        attempt(round1, sam, "SOLVING", 0, null);

        boolean jobEnded = waitsForTheLockHolder(
                "SELECT id FROM game_sessions WHERE id = ? FOR NO KEY UPDATE", game,
                () -> done(adapter.endByHost(game, HOST, 1, GO.plusSeconds(60))),
                () -> adapter.endIfOverdue(game, 1, DEADLINE.plusSeconds(1)));

        assertFalse(jobEnded);
        assertEquals("ENDED HOST " + GO.plusSeconds(60), round(game, 1));
        assertEquals("ENDED_BY_HOST 0", attempt(round1, sam));
    }

    /**
     * Sam's verified final answer is being saved: the save holds the round's
     * door. The host's end waits for it, then sees the finish and scores it,
     * instead of closing Sam's attempt as ended by the host.
     */
    @Test
    void anEndWaitsForASaveInsideTheDoorAndCountsItsFinish() throws Exception {
        attempt(round1, sam, "SOLVING", 0, null);

        GameSession ended = waitsForTheLockHolder(
                "SELECT id FROM session_rounds WHERE id = ? FOR SHARE", round1,
                () -> jdbc.update("""
                        UPDATE player_attempts
                        SET status = 'VERIFIED_FINISHED', verified_finished_at = ?, attempt_revision = 2
                        WHERE round_id = ? AND participant_id = ?
                        """, Timestamp.from(GO.plusSeconds(100)), round1, sam),
                () -> done(adapter.endByHost(game, HOST, 1, GO.plusSeconds(120))));

        assertEquals(SessionState.BETWEEN_ROUNDS, ended.state());
        // 200 of 300 seconds left.
        assertEquals("VERIFIED_FINISHED 667", attempt(round1, sam));
    }

    /** A save arriving after the end finds the door shut. */
    @Test
    void aSaveAfterTheEndFindsTheDoorShut() {
        done(adapter.endByHost(game, HOST, 1, GO.plusSeconds(60)));

        Boolean entered = new TransactionTemplate(transactionManager)
                .execute(status -> roundDoor.enterIfNotEnded(round1));

        assertEquals(Boolean.FALSE, entered);
    }

    /** LS-8d: one transaction ends the round, scores it, and closes the game. */
    @Test
    void theHostEndsTheGameDuringARoundAndEveryAttemptIsScored() {
        attempt(round1, alex, "VERIFIED_FINISHED", 0, GO.plusSeconds(60));
        attempt(round1, sam, "SOLVING", 0, null);

        EndedGame ended = adapter.endGameByHost(game, HOST, GO.plusSeconds(120)).orElseThrow();

        assertEquals(OptionalInt.of(1), ended.endedRound());
        assertTrue(ended.closed());
        assertEquals(Optional.of(new GameClosing(GO.plusSeconds(120), GameEndReason.ENDED_BY_HOST)),
                ended.game().closing());
        assertEquals("ENDED HOST " + GO.plusSeconds(120), round(game, 1));
        assertEquals("PENDING null null", round(game, 2));
        assertEquals("FINISHED " + GO.plusSeconds(120), game(game));
        assertEquals("ENDED_BY_HOST", endReason(game));
        assertEquals("VERIFIED_FINISHED 800", attempt(round1, alex));
        assertEquals("ENDED_BY_HOST 0", attempt(round1, sam));
        assertFalse(sessions.existsByJoinCodeAndStateNot(PIN, SessionState.FINISHED));
    }

    @Test
    void theHostEndsAGameWithoutARunningRound() {
        long lobby = game("111111", 5);
        done(adapter.endByHost(game, HOST, 1, GO.plusSeconds(60)));

        EndedGame endedLobby = adapter.endGameByHost(lobby, HOST, GO).orElseThrow();
        EndedGame endedBetween = adapter.endGameByHost(game, HOST, GO.plusSeconds(90)).orElseThrow();

        assertEquals(OptionalInt.empty(), endedLobby.endedRound());
        assertTrue(endedLobby.closed());
        assertEquals("FINISHED " + GO, game(lobby));
        assertEquals("ENDED_BY_HOST", endReason(lobby));
        assertTrue(endedBetween.closed());
        assertEquals("ENDED HOST " + GO.plusSeconds(60), round(game, 1));
        assertEquals("FINISHED " + GO.plusSeconds(90), game(game));
    }

    @Test
    void endingTheGameDuringItsLastRoundCompletesIt() {
        long oneRound = game("111111", 5);
        player(oneRound, "Lee", 4);
        start(oneRound, 1, WHISTLE);

        EndedGame ended = adapter.endGameByHost(oneRound, HOST, GO.plusSeconds(30)).orElseThrow();

        assertEquals(OptionalInt.of(1), ended.endedRound());
        assertFalse(ended.closed());
        assertEquals("COMPLETED", endReason(oneRound));
    }

    /** Pressed after the deadline, before the job's tick: time had run out first, and the game still ends now. */
    @Test
    void endingTheGameAfterTheDeadlineCountsTheRoundAsTimeUp() {
        attempt(round1, sam, "SOLVING", 0, null);

        adapter.endGameByHost(game, HOST, DEADLINE.plusSeconds(1)).orElseThrow();

        assertEquals("ENDED TIME_UP " + DEADLINE, round(game, 1));
        assertEquals("TIMEOUT 0", attempt(round1, sam));
        assertEquals("FINISHED " + DEADLINE.plusSeconds(1), game(game));
    }

    @Test
    void endingAFinishedGameAgainOrSomeoneElsesChangesNothing() {
        assertEquals(Optional.empty(), adapter.endGameByHost(game, OTHER_HOST, GO));
        assertEquals(Optional.empty(), adapter.endGameByHost(game + 100, HOST, GO));
        assertEquals("IN_ROUND null", game(game));

        GameSession first = adapter.endGameByHost(game, HOST, GO.plusSeconds(60)).orElseThrow().game();
        assertEquals(new EndedGame(first, OptionalInt.empty(), false),
                adapter.endGameByHost(game, HOST, GO.plusSeconds(61)).orElseThrow());
        assertEquals("FINISHED " + GO.plusSeconds(60), game(game));
    }

    /** Sam's last answer is being saved: ending the game waits for it and counts the finish. */
    @Test
    void endingTheGameWaitsForASaveInsideTheDoor() throws Exception {
        attempt(round1, sam, "SOLVING", 0, null);

        EndedGame ended = waitsForTheLockHolder(
                "SELECT id FROM session_rounds WHERE id = ? FOR SHARE", round1,
                () -> jdbc.update("""
                        UPDATE player_attempts
                        SET status = 'VERIFIED_FINISHED', verified_finished_at = ?, attempt_revision = 2
                        WHERE round_id = ? AND participant_id = ?
                        """, Timestamp.from(GO.plusSeconds(100)), round1, sam),
                () -> adapter.endGameByHost(game, HOST, GO.plusSeconds(120)).orElseThrow());

        assertTrue(ended.closed());
        assertEquals("VERIFIED_FINISHED 667", attempt(round1, sam));
    }

    /** The round ran out while the host pressed: the job was first, and the game still ends as asked. */
    @Test
    void endingTheGameBehindTheJobsEndClosesItWithoutARound() throws Exception {
        EndedGame ended = waitsForTheLockHolder(
                "SELECT id FROM game_sessions WHERE id = ? FOR NO KEY UPDATE", game,
                () -> adapter.endIfOverdue(game, 1, DEADLINE.plusSeconds(1)),
                () -> adapter.endGameByHost(game, HOST, DEADLINE.plusSeconds(2)).orElseThrow());

        assertEquals(OptionalInt.empty(), ended.endedRound());
        assertTrue(ended.closed());
        assertEquals("ENDED TIME_UP " + DEADLINE, round(game, 1));
    }

    /** The round never got going, so nobody has points, but it was started and counts as played. */
    @Test
    void endingTheGameDuringACountdownEndsThatRoundToo() {
        EndedGame ended = adapter.endGameByHost(game, HOST, WHISTLE.plusSeconds(2)).orElseThrow();

        assertEquals(OptionalInt.of(1), ended.endedRound());
        assertTrue(ended.closed());
        assertEquals("ENDED HOST " + WHISTLE.plusSeconds(2), round(game, 1));
        assertEquals("ENDED_BY_HOST", endReason(game));
    }

    /** The host's second tab starts the round at the same moment: the round that just started ends too. */
    @Test
    void endingTheGameBehindARoundStartEndsThatRound() throws Exception {
        long lobby = game("111111", 5, 5);
        player(lobby, "Lee", 4);

        EndedGame ended = waitsForTheLockHolder(
                "SELECT id FROM game_sessions WHERE id = ? FOR NO KEY UPDATE", lobby,
                () -> start(lobby, 1, WHISTLE),
                () -> adapter.endGameByHost(lobby, HOST, WHISTLE.plusSeconds(1)).orElseThrow());

        assertEquals(OptionalInt.of(1), ended.endedRound());
        assertTrue(ended.closed());
        assertEquals("ENDED HOST " + WHISTLE.plusSeconds(1), round(lobby, 1));
        assertEquals("FINISHED " + WHISTLE.plusSeconds(1), game(lobby));
    }

    /** The last player finished while the host pressed: their finish ended the round, and the game still ends. */
    @Test
    void endingTheGameBehindTheLastFinishKeepsThatEnd() throws Exception {
        for (long player : new long[] { alex, sam, kim }) {
            attempt(round1, player, "VERIFIED_FINISHED", 0, GO.plusSeconds(60));
        }

        EndedGame ended = waitsForTheLockHolder(
                "SELECT id FROM game_sessions WHERE id = ? FOR NO KEY UPDATE", game,
                () -> adapter.endIfAllFinished(round1, GO.plusSeconds(60)),
                () -> adapter.endGameByHost(game, HOST, GO.plusSeconds(61)).orElseThrow());

        assertEquals(OptionalInt.empty(), ended.endedRound());
        assertTrue(ended.closed());
        assertEquals("ENDED ALL_FINISHED " + GO.plusSeconds(60), round(game, 1));
        assertEquals("VERIFIED_FINISHED 800", attempt(round1, alex));
        assertEquals("FINISHED " + GO.plusSeconds(61), game(game));
    }

    @Test
    void needsItsDependencies() {
        assertThrows(IllegalArgumentException.class, () -> new JpaRoundEndingAdapter(null, null, null, null));
    }

    private static GameSession done(RoundControlResult result) {
        return assertInstanceOf(RoundControlResult.Done.class, result).session();
    }

    /**
     * Another transaction takes a lock with {@code lockSql} and then does
     * {@code holderWork}. The {@code waiter} must wait for it to commit, and
     * only then give its answer.
     */
    private <T> T waitsForTheLockHolder(String lockSql, long rowId, Runnable holderWork, Callable<T> waiter)
            throws Exception {
        var holding = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            Future<?> holder = threads.submit(() -> new TransactionTemplate(transactionManager)
                    .executeWithoutResult(status -> {
                        jdbc.queryForObject(lockSql, Long.class, rowId);
                        holding.countDown();
                        awaitQuietly(release);
                        holderWork.run();
                    }));
            assertTrue(holding.await(10, TimeUnit.SECONDS));

            Future<T> waiting = threads.submit(waiter);

            assertThrows(TimeoutException.class, () -> waiting.get(300, TimeUnit.MILLISECONDS),
                    "it must wait while another transaction holds the lock");
            release.countDown();
            holder.get(10, TimeUnit.SECONDS);
            return waiting.get(10, TimeUnit.SECONDS);
        } finally {
            release.countDown();
            threads.shutdownNow();
        }
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** A game in the lobby with one PENDING round per time limit. */
    private long game(String code, int... timeLimits) {
        long id = jdbc.queryForObject("""
                INSERT INTO game_sessions (host_user_id, join_code, title, difficulty, mode, penalties_enabled,
                                           spectating_enabled, state, launched_at)
                VALUES (?, ?, 'Friday race', 'EASY', 'CHALLENGE', true, false, 'LOBBY', '2026-12-06T09:00:00Z')
                RETURNING id
                """, Long.class, HOST, code);
        for (int n = 1; n <= timeLimits.length; n++) {
            jdbc.update("""
                    INSERT INTO session_rounds (session_id, round_number, problem_id, time_limit_minutes, state)
                    VALUES (?, ?, ?, ?, 'PENDING')
                    """, id, n, problem, timeLimits[n - 1]);
        }
        return id;
    }

    /** What the host's start saves: the round counting down from {@code countdown}, and the game in a round. */
    private void start(long gameId, int roundNumber, Instant countdown) {
        jdbc.update("""
                UPDATE session_rounds
                SET state = 'COUNTDOWN', countdown_started_at = ?, started_at = ?,
                    deadline_at = CAST(? AS timestamptz) + time_limit_minutes * INTERVAL '1 minute'
                WHERE session_id = ? AND round_number = ?
                """, Timestamp.from(countdown), Timestamp.from(countdown.plusSeconds(5)),
                Timestamp.from(countdown.plusSeconds(5)), gameId, roundNumber);
        jdbc.update("UPDATE game_sessions SET state = 'IN_ROUND' WHERE id = ?", gameId);
    }

    private long roundId(long gameId, int roundNumber) {
        return jdbc.queryForObject("SELECT id FROM session_rounds WHERE session_id = ? AND round_number = ?",
                Long.class, gameId, roundNumber);
    }

    private long player(long gameId, String nickname, int seat) {
        return jdbc.queryForObject("""
                INSERT INTO participants (session_id, nickname, avatar, seat_token_digest, joined_at)
                VALUES (?, ?, 'STAR', ?, ?) RETURNING id
                """, Long.class, gameId, nickname, "%064x".formatted(seat),
                Timestamp.from(Instant.parse("2026-12-06T09:30:00Z").plusSeconds(seat)));
    }

    /** A saved attempt in the round, before it is closed. */
    private void attempt(long roundId, long player, String status, int incorrectFinals, Instant finishedAt) {
        jdbc.update("""
                INSERT INTO player_attempts (session_id, round_id, participant_id, attempt_revision, status,
                                             incorrect_final_submissions, verified_finished_at, created_at,
                                             updated_at)
                SELECT session_id, id, ?, 1, ?, ?, ?, ?, ? FROM session_rounds WHERE id = ?
                """, player, status, incorrectFinals, finishedAt == null ? null : Timestamp.from(finishedAt),
                Timestamp.from(GO), Timestamp.from(GO), roundId);
    }

    /** The round's stored state, end reason, and end time. */
    private String round(long gameId, int roundNumber) {
        return jdbc.queryForObject("""
                SELECT state, end_reason, ended_at FROM session_rounds WHERE session_id = ? AND round_number = ?
                """, (rows, n) -> rows.getString(1) + " " + rows.getString(2) + " " + instant(rows.getTimestamp(3)),
                gameId, roundNumber);
    }

    /** The game's stored state and end time. */
    private String game(long gameId) {
        return jdbc.queryForObject("SELECT state, ended_at FROM game_sessions WHERE id = ?",
                (rows, n) -> rows.getString(1) + " " + instant(rows.getTimestamp(2)), gameId);
    }

    /** The attempt's stored status and points. */
    private String endReason(long gameId) {
        return jdbc.queryForObject("SELECT end_reason FROM game_sessions WHERE id = ?", String.class, gameId);
    }

    private String attempt(long roundId, long player) {
        return jdbc.queryForObject("""
                SELECT status, completion_points FROM player_attempts WHERE round_id = ? AND participant_id = ?
                """, (rows, n) -> rows.getString(1) + " " + rows.getObject(2), roundId, player);
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    private static Instant instant(Timestamp time) {
        return time == null ? null : time.toInstant();
    }
}
