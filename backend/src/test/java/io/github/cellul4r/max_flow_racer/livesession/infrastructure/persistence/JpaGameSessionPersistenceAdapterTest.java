package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import static io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.SessionPersistenceFixtures.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.OptionalLong;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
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

import io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence.repository.GameConfigurationJpaRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.AwayHost;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.RoundControlResult;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.HostAbsence;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.NewGameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundControlRefusal;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.GameSessionEntity;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.GameSessionJpaRepository;
import io.github.cellul4r.max_flow_racer.support.TestAccounts;

/**
 * Integration test against PostgreSQL. The class is not transactional, so every
 * adapter call runs and commits in its own transaction, as in production.
 * Problems and the source configuration are inserted with SQL: their own
 * adapters are tested elsewhere.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(JpaGameSessionPersistenceAdapter.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaGameSessionPersistenceAdapterTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final long CONFIGURATION = 1;
    private static final long MISSING_PROBLEM = 999;
    /** When the host starts round 1 in the round tests. */
    private static final Instant WHISTLE = Instant.parse("2026-12-07T10:00:00Z");

    @Autowired
    private JpaGameSessionPersistenceAdapter adapter;

    @Autowired
    private GameConfigurationJpaRepository configurations;

    @Autowired
    private GameSessionJpaRepository sessions;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void insertThreeProblemsAndAConfiguration() {
        TestAccounts.withIds(jdbc, HOST);
        jdbc.execute("""
                INSERT INTO graph_problems (owner_user_id, difficulty, generation_seed, generator_version, reference_max_flow)
                VALUES (42, 'MEDIUM', 1, 'v1', 5), (42, 'MEDIUM', 2, 'v1', 6), (42, 'MEDIUM', 3, 'v1', 7)
                """);
        jdbc.execute("""
                INSERT INTO game_configurations
                    (owner_user_id, title, difficulty, mode, penalties_enabled, spectating_enabled, created_at, updated_at)
                VALUES (42, 'Friday race', 'MEDIUM', 'CHALLENGE', true, false, '2026-12-01Z', '2026-12-01Z')
                """);
        jdbc.execute("INSERT INTO round_configurations VALUES (1, 1, 1, 5), (1, 2, 2, 10), (1, 3, 3, 15)");
    }

    @AfterEach
    void deleteAllRows() {
        jdbc.execute("""
                TRUNCATE participants, session_rounds, game_sessions, round_configurations, game_configurations,
                         graph_edges, graph_nodes, graph_problems
                RESTART IDENTITY CASCADE
                """);
    }

    @Test
    void savesASessionAndLoadsItBackUnchanged() {
        NewGameSession session = launched(CONFIGURATION, "012345", 1, 2, 3);

        GameSession created = adapter.createIfJoinCodeFree(session).orElseThrow();

        assertTrue(created.id() > 0);
        assertEquals(session.withId(created.id()), created);
        assertEquals(Optional.of(created), adapter.findByIdAndHostId(created.id(), HOST));
        assertEquals("012345", jdbc.queryForObject("SELECT join_code FROM game_sessions", String.class));
        assertEquals(List.of(List.of(1, 1L, 5, "PENDING"), List.of(2, 2L, 10, "PENDING"), List.of(3, 3L, 15, "PENDING")),
                roundRows(created.id()));
    }

    @Test
    void aCodeHeldByAnUnfinishedSessionSavesNothing() {
        adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1, 2)).orElseThrow();

        assertEquals(Optional.empty(), adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 3)));
        assertEquals(1, count("game_sessions"));
        assertEquals(2, count("session_rounds"));
    }

    @Test
    void aFinishedSessionsCodeCanBeUsedAgain() {
        adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1)).orElseThrow();
        // The test finishes the session directly, as closed for a host who left at launch (V5 and V6 rows).
        jdbc.update("""
                UPDATE game_sessions
                SET state = 'FINISHED', ended_at = launched_at, end_reason = 'HOST_LEFT',
                    host_disconnected_at = launched_at
                """);

        var reused = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1));

        assertTrue(reused.isPresent());
        assertEquals(2, count("game_sessions"));
    }

    @Test
    void anotherHostOrAMissingIdFindsNothing() {
        GameSession created = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1)).orElseThrow();

        assertEquals(Optional.empty(), adapter.findByIdAndHostId(created.id(), OTHER_HOST));
        assertEquals(Optional.empty(), adapter.findByIdAndHostId(Long.MAX_VALUE, HOST));
    }

    @Test
    void deletingTheSourceConfigurationKeepsTheFrozenSession() {
        GameSession created = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1, 2)).orElseThrow();

        long deleted = new TransactionTemplate(transactionManager)
                .execute(status -> configurations.deleteByIdAndOwnerUserId(CONFIGURATION, HOST));

        assertEquals(1, deleted);
        assertEquals(Optional.of(new GameSession(created.id(), created.hostId(), OptionalLong.empty(),
                created.joinCode(), created.settings(), created.state(), created.launchedAt(), created.schedule(),
                created.hostAbsence(), created.closing())),
                adapter.findByIdAndHostId(created.id(), HOST));
    }

    @Test
    void aFailedSaveLeavesNoRowsBehind() {
        NewGameSession broken = launched(CONFIGURATION, "482915", 1, MISSING_PROBLEM);

        assertThrows(DataIntegrityViolationException.class, () -> adapter.createIfJoinCodeFree(broken));
        assertEquals(0, count("game_sessions"));
        assertEquals(0, count("session_rounds"));
    }

    @Test
    void aStartedRoundIsSavedAndLoadsBackUnchanged() {
        GameSession created = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1, 2)).orElseThrow();
        List<Long> roundIds = roundIds(created.id());

        GameSession started = change(created.id(), game -> game.startRound(1, 3, WHISTLE));

        assertEquals(Optional.of(started), adapter.findByIdAndHostId(created.id(), HOST));
        assertEquals(roundIds, roundIds(created.id()), "the round rows keep their IDs");
        assertEquals(List.of(List.of(1, 1L, 5, "COUNTDOWN"), List.of(2, 2L, 10, "PENDING")), roundRows(created.id()));
    }

    /** The host's "Start now": the database accepts the round's new times, and only their own host may ask. */
    @Test
    void aSkippedCountdownIsSavedAndLoadsBackUnchanged() {
        GameSession created = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1, 2)).orElseThrow();
        long id = created.id();
        Instant now = WHISTLE.plusSeconds(2);
        assertEquals(new RoundControlResult.Refused(RoundControlRefusal.ROUND_NOT_STARTED),
                adapter.skipCountdown(id, HOST, 1, now));
        GameSession countingDown = change(id, game -> game.startRound(1, 3, WHISTLE));

        assertEquals(new RoundControlResult.NoSession(), adapter.skipCountdown(id, OTHER_HOST, 1, now));
        assertEquals(Optional.of(countingDown), adapter.findByIdAndHostId(id, HOST));

        GameSession started = adapter.skipCountdown(id, HOST, 1, now).sessionOrThrow();

        assertEquals(countingDown.skipCountdown(1, now), started);
        assertEquals(Optional.of(started), adapter.findByIdAndHostId(id, HOST));
        assertEquals(List.of(List.of(1, 1L, 5, "ACTIVE"), List.of(2, 2L, 10, "PENDING")), roundRows(id));
    }

    @Test
    void aWholeGameIsSavedRoundByRoundAndStoresWhenItFinished() {
        GameSession created = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1, 2)).orElseThrow();
        Instant roundTwoWhistle = WHISTLE.plusSeconds(120);
        Instant roundTwoDeadline = roundTwoWhistle.plusSeconds(5 + 600);

        change(created.id(), game -> game.startRound(1, 3, WHISTLE));
        GameSession betweenRounds = change(created.id(),
                game -> game.endRound(1, RoundEndReason.HOST, WHISTLE.plusSeconds(65)));
        assertEquals(Optional.of(betweenRounds), adapter.findByIdAndHostId(created.id(), HOST));

        change(created.id(), game -> game.startRound(2, 3, roundTwoWhistle));
        GameSession finished = change(created.id(),
                game -> game.endRound(2, RoundEndReason.TIME_UP, roundTwoDeadline));

        assertEquals(SessionState.FINISHED, finished.state());
        assertEquals(Optional.of(finished), adapter.findByIdAndHostId(created.id(), HOST));
        assertEquals(roundTwoDeadline, jdbc.queryForObject("SELECT ended_at FROM game_sessions WHERE id = ?",
                Timestamp.class, created.id()).toInstant());
        assertEquals(List.of("HOST", "TIME_UP"), jdbc.queryForList(
                "SELECT end_reason FROM session_rounds WHERE session_id = ? ORDER BY round_number", String.class,
                created.id()));
    }

    /** HOST-AUTH HA-4: only a page of a game that goes on keeps its host logged in. */
    @Test
    void tellsUnfinishedGamesFromFinishedOnes() {
        long finished = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1)).orElseThrow().id();
        change(finished, game -> game.startRound(1, 3, WHISTLE));
        change(finished, game -> game.endRound(1, RoundEndReason.HOST, WHISTLE.plusSeconds(65)));
        long inTheLobby = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482916", 1)).orElseThrow().id();

        assertTrue(adapter.anyUnfinished(Set.of(inTheLobby)));
        assertTrue(adapter.anyUnfinished(Set.of(finished, inTheLobby)));
        assertFalse(adapter.anyUnfinished(Set.of(finished)));
        assertFalse(adapter.anyUnfinished(Set.of()));
    }

    @Test
    void aHostWhoLeavesReturnsAndNeverComesBackClosesTheGameAndItLoadsBackUnchanged() {
        GameSession created = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1, 2)).orElseThrow();
        Instant firstDrop = WHISTLE.plusSeconds(30);
        Instant secondDrop = WHISTLE.plusSeconds(90);
        Instant roundOneDeadline = WHISTLE.plusSeconds(5 + 300);
        Instant closing = secondDrop.plusSeconds(7 * 60);

        change(created.id(), game -> game.hostReturned().startRound(1, 3, WHISTLE).hostLeft(firstDrop));
        assertEquals(firstDrop, jdbc.queryForObject("SELECT host_disconnected_at FROM game_sessions WHERE id = ?",
                Timestamp.class, created.id()).toInstant());

        change(created.id(), GameSession::hostReturned);
        assertEquals(1, jdbc.queryForObject(
                "SELECT count(*) FROM game_sessions WHERE id = ? AND host_disconnected_at IS NULL", Integer.class,
                created.id()));

        change(created.id(), game -> game.hostLeft(secondDrop));
        change(created.id(), game -> game.endRound(1, RoundEndReason.TIME_UP, roundOneDeadline));
        GameSession closed = change(created.id(), game -> game.closeForAbsentHost(closing));

        assertEquals(Optional.of(closed), adapter.findByIdAndHostId(created.id(), HOST));
        assertEquals(Map.of("state", "FINISHED", "end_reason", "HOST_LEFT"), jdbc.queryForMap(
                "SELECT state, end_reason FROM game_sessions WHERE id = ?", created.id()));
        assertEquals(closing, jdbc.queryForObject("SELECT ended_at FROM game_sessions WHERE id = ?",
                Timestamp.class, created.id()).toInstant());
        assertEquals(secondDrop, jdbc.queryForObject("SELECT host_disconnected_at FROM game_sessions WHERE id = ?",
                Timestamp.class, created.id()).toInstant());
    }

    @Test
    void theHostLeavingAndReturningIsStoredAndTheReturnSaysHowLongTheyWereAway() {
        GameSession created = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1)).orElseThrow();
        Instant left = WHISTLE.plusSeconds(30);
        assertEquals(Optional.of(HostAbsence.since(created.launchedAt())), adapter.hostReturned(created.id(), HOST));

        adapter.hostLeft(created.id(), HOST, left);
        adapter.hostLeft(created.id(), HOST, left.plusSeconds(10));
        assertEquals(HostAbsence.since(left), adapter.findByIdAndHostId(created.id(), HOST).orElseThrow()
                .hostAbsence());

        assertEquals(Optional.of(HostAbsence.since(left)), adapter.hostReturned(created.id(), HOST));
        assertEquals(created.hostReturned(), adapter.findByIdAndHostId(created.id(), HOST).orElseThrow());
        assertEquals(Optional.empty(), adapter.hostReturned(created.id(), HOST), "the host was not away");
    }

    @Test
    void anotherHostOrAMissingGameChangesNoPresence() {
        GameSession created = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1)).orElseThrow();
        adapter.hostReturned(created.id(), HOST);

        adapter.hostLeft(created.id(), HOST + 1, WHISTLE);
        adapter.hostLeft(created.id() + 100, HOST, WHISTLE);
        assertEquals(created.hostReturned(), adapter.findByIdAndHostId(created.id(), HOST).orElseThrow());

        adapter.hostLeft(created.id(), HOST, WHISTLE);
        assertEquals(Optional.empty(), adapter.hostReturned(created.id(), HOST + 1));
        assertEquals(Optional.empty(), adapter.hostReturned(created.id() + 100, HOST));
        assertEquals(HostAbsence.since(WHISTLE), adapter.findByIdAndHostId(created.id(), HOST).orElseThrow()
                .hostAbsence());
    }

    @Test
    void atStartupEveryUnfinishedGameWithItsHostPresentCountsTheHostAsAway() {
        GameSession present = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "111111", 1)).orElseThrow();
        GameSession awayEarlier = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "222222", 1)).orElseThrow();
        GameSession finished = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "333333", 1)).orElseThrow();
        GameSession neverWatched = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "444444", 1)).orElseThrow();
        adapter.hostReturned(present.id(), HOST);
        adapter.hostReturned(awayEarlier.id(), HOST);
        adapter.hostReturned(finished.id(), HOST);
        adapter.hostLeft(awayEarlier.id(), HOST, WHISTLE);
        change(finished.id(), game -> game.startRound(1, 3, WHISTLE));
        GameSession finishedGame = change(finished.id(),
                game -> game.endRound(1, RoundEndReason.HOST, WHISTLE.plusSeconds(65)));
        Instant startup = WHISTLE.plusSeconds(600);

        assertEquals(1, adapter.markHostsAwayAt(startup));

        assertEquals(HostAbsence.since(startup), hostAbsenceOf(present.id()));
        assertEquals(HostAbsence.since(WHISTLE), hostAbsenceOf(awayEarlier.id()));
        assertEquals(HostAbsence.since(neverWatched.launchedAt()), hostAbsenceOf(neverWatched.id()));
        assertEquals(finishedGame, adapter.findByIdAndHostId(finished.id(), HOST).orElseThrow());
    }

    /** LS-7d: the closing job's search: unfinished games whose host left at or before a time, longest away first. */
    @Test
    void findsTheUnfinishedGamesWhoseHostHasBeenAwaySinceATime() {
        long later = awayGame("111111", WHISTLE);
        long earlier = awayGame("222222", WHISTLE.minusSeconds(60));
        awayGame("333333", WHISTLE.plusSeconds(1));
        long present = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "444444", 1)).orElseThrow().id();
        adapter.hostReturned(present, HOST);
        long closed = awayGame("555555", WHISTLE.minusSeconds(3600));
        assertTrue(adapter.closeIfDue(closed, WHISTLE));

        assertEquals(List.of(new AwayHost(earlier, WHISTLE.minusSeconds(60)), new AwayHost(later, WHISTLE)),
                adapter.findHostsAwaySince(WHISTLE));
    }

    @Test
    void aHostIsStillAwayOnlyDuringTheSameAbsenceOfAnUnfinishedGame() {
        long id = awayGame("482915", WHISTLE);
        AwayHost found = new AwayHost(id, WHISTLE);
        assertTrue(adapter.isStillAway(found));

        adapter.hostReturned(id, HOST);
        assertFalse(adapter.isStillAway(found));
        adapter.hostLeft(id, HOST, WHISTLE.plusSeconds(30));
        assertFalse(adapter.isStillAway(found), "leaving again is another absence");

        adapter.closeIfDue(id, WHISTLE.plusSeconds(3600));
        assertFalse(adapter.isStillAway(new AwayHost(id, WHISTLE.plusSeconds(30))));
    }

    @Test
    void closesADueGameOnceAndFreesItsCode() {
        long id = awayGame("482915", WHISTLE);
        Instant closing = WHISTLE.plusSeconds(7 * 60);

        assertFalse(adapter.closeIfDue(id, closing.minusSeconds(1)));
        assertTrue(adapter.closeIfDue(id, closing));
        assertFalse(adapter.closeIfDue(id, closing.plusSeconds(1)));
        assertFalse(adapter.closeIfDue(id + 100, closing));

        GameSession closed = adapter.findByIdAndHostId(id, HOST).orElseThrow();
        assertEquals(Optional.of(GameEndReason.HOST_LEFT), closed.endReason());
        assertEquals(Optional.of(closing), closed.endedAt());
        assertTrue(adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1)).isPresent());
    }

    @Test
    void aRunningRoundIsNotCutShortByTheClosing() {
        long id = awayGame("482915", WHISTLE);
        GameSession running = change(id, game -> game.startRound(1, 3, WHISTLE));

        assertFalse(adapter.closeIfDue(id, WHISTLE.plusSeconds(3600)));

        assertEquals(Optional.of(running), adapter.findByIdAndHostId(id, HOST));
    }

    /** The host's return holds the game first: the closing waits, then finds the host present. */
    @Test
    void aClosingWaitingBehindTheHostsReturnLeavesTheGameOpen() throws Exception {
        long id = awayGame("482915", WHISTLE);
        var holding = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            Future<?> returning = threads.submit(() -> new TransactionTemplate(transactionManager)
                    .executeWithoutResult(status -> {
                        adapter.hostReturned(id, HOST);
                        holding.countDown();
                        awaitQuietly(release);
                    }));
            assertTrue(holding.await(10, TimeUnit.SECONDS));

            Future<Boolean> closing = threads.submit(() -> adapter.closeIfDue(id, WHISTLE.plusSeconds(3600)));

            assertThrows(TimeoutException.class, () -> closing.get(300, TimeUnit.MILLISECONDS),
                    "the closing must wait while the return holds the game");
            release.countDown();
            returning.get(10, TimeUnit.SECONDS);
            assertFalse(closing.get(10, TimeUnit.SECONDS));
        } finally {
            release.countDown();
            threads.shutdownNow();
        }
        assertEquals(SessionState.LOBBY, adapter.findByIdAndHostId(id, HOST).orElseThrow().state());
    }

    /** The closing came first: the returning host ends no absence, so players hear no "back". */
    @Test
    void aHostReturningAfterTheClosingEndsNoAbsence() {
        long id = awayGame("482915", WHISTLE);
        adapter.closeIfDue(id, WHISTLE.plusSeconds(3600));

        assertEquals(Optional.empty(), adapter.hostReturned(id, HOST));
    }

    /** LS-8c: the search for forgotten games: launched, and any round ended, at or before a time. */
    @Test
    void findsTheGamesThatHaveWaitedForARoundSinceATime() {
        GameSession first = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "111111", 1, 2)).orElseThrow();
        Instant launched = first.launchedAt();
        long lobby = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "222222", 1)).orElseThrow().id();
        long betweenRounds = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "333333", 1, 2)).orElseThrow().id();
        long running = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "444444", 1, 2)).orElseThrow().id();
        long finished = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "555555", 1)).orElseThrow().id();
        Instant roundEnd = WHISTLE.plusSeconds(65);
        change(betweenRounds, game -> game.startRound(1, 3, WHISTLE).endRound(1, RoundEndReason.HOST, roundEnd));
        change(running, game -> game.startRound(1, 3, WHISTLE));
        change(finished, game -> game.startRound(1, 3, WHISTLE).endRound(1, RoundEndReason.HOST, roundEnd));

        assertEquals(List.of(), adapter.findGamesIdleSince(launched.minusSeconds(1)));
        assertEquals(List.of(first.id(), lobby), adapter.findGamesIdleSince(launched));
        assertEquals(List.of(first.id(), lobby), adapter.findGamesIdleSince(roundEnd.minusSeconds(1)));
        assertEquals(List.of(first.id(), lobby, betweenRounds), adapter.findGamesIdleSince(roundEnd));
    }

    @Test
    void closesAForgottenGameOnceAndFreesItsCode() {
        GameSession lobby = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1)).orElseThrow();
        long id = lobby.id();
        adapter.hostReturned(id, HOST);
        Instant tooLong = lobby.openUntil().orElseThrow();

        assertFalse(adapter.closeIfOpenTooLong(id, tooLong.minusSeconds(1)));
        assertTrue(adapter.closeIfOpenTooLong(id, tooLong));
        assertFalse(adapter.closeIfOpenTooLong(id, tooLong.plusSeconds(1)));
        assertFalse(adapter.closeIfOpenTooLong(id + 100, tooLong));

        GameSession closed = adapter.findByIdAndHostId(id, HOST).orElseThrow();
        assertEquals(lobby.hostReturned().closeAfterTooLong(tooLong), closed);
        assertTrue(adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1)).isPresent());
    }

    /** The host's Start holds the game first: the closing waits, then finds a round running. */
    @Test
    void aClosingWaitingBehindARoundStartLeavesTheGameOpen() throws Exception {
        GameSession lobby = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1, 2)).orElseThrow();
        Instant tooLong = lobby.openUntil().orElseThrow();
        var holding = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            Future<?> starting = threads.submit(() -> new TransactionTemplate(transactionManager)
                    .executeWithoutResult(status -> {
                        change(lobby.id(), game -> game.startRound(1, 3, tooLong));
                        holding.countDown();
                        awaitQuietly(release);
                    }));
            assertTrue(holding.await(10, TimeUnit.SECONDS));

            Future<Boolean> closing = threads.submit(() -> adapter.closeIfOpenTooLong(lobby.id(), tooLong));

            assertThrows(TimeoutException.class, () -> closing.get(300, TimeUnit.MILLISECONDS),
                    "the closing must wait while the start holds the game");
            release.countDown();
            starting.get(10, TimeUnit.SECONDS);
            assertFalse(closing.get(10, TimeUnit.SECONDS));
        } finally {
            release.countDown();
            threads.shutdownNow();
        }
        assertEquals(SessionState.IN_ROUND, adapter.findByIdAndHostId(lobby.id(), HOST).orElseThrow().state());
    }

    @Test
    void aGameThatPlaysItsLastRoundIsStoredAsCompleted() {
        GameSession created = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1)).orElseThrow();

        change(created.id(), game -> game.startRound(1, 3, WHISTLE));
        change(created.id(), game -> game.endRound(1, RoundEndReason.HOST, WHISTLE.plusSeconds(65)));

        assertEquals("COMPLETED", jdbc.queryForObject("SELECT end_reason FROM game_sessions WHERE id = ?",
                String.class, created.id()));
    }

    @Test
    void theLockedFindFindsOnlyTheHostsGame() {
        GameSession created = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1)).orElseThrow();

        assertEquals(Optional.empty(), new TransactionTemplate(transactionManager).execute(
                status -> sessions.findLockedByIdAndHostUserId(created.id(), OTHER_HOST)));
        assertEquals(Optional.empty(), new TransactionTemplate(transactionManager).execute(
                status -> sessions.findLockedByIdAndHostUserId(Long.MAX_VALUE, HOST)));
    }

    /** The host's start: the round counts down from the whistle, and the game is in a round. */
    @Test
    void theHostStartsTheFirstRoundAndItLoadsBackCountingDown() {
        GameSession created = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1, 2)).orElseThrow();
        insertPlayer(created.id(), "Alex", 1);

        RoundControlResult result = adapter.startRound(created.id(), HOST, 1, WHISTLE);

        GameSession expected = created.startRound(1, 1, WHISTLE);
        assertEquals(new RoundControlResult.Done(expected), result);
        assertEquals(Optional.of(expected), adapter.findByIdAndHostId(created.id(), HOST));
        assertEquals(List.of(List.of(1, 1L, 5, "COUNTDOWN"), List.of(2, 2L, 10, "PENDING")), roundRows(created.id()));
        assertEquals("IN_ROUND", jdbc.queryForObject("SELECT state FROM game_sessions", String.class));
    }

    @Test
    void aRefusedStartChangesNothing() {
        GameSession created = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1, 2)).orElseThrow();
        insertPlayer(created.id(), "Gone", 1);
        jdbc.update("UPDATE participants SET removed_at = '2026-12-07T09:59:00Z'");

        assertEquals(new RoundControlResult.Refused(RoundControlRefusal.NO_PLAYERS),
                adapter.startRound(created.id(), HOST, 1, WHISTLE));
        insertPlayer(created.id(), "Alex", 2);
        assertEquals(new RoundControlResult.Refused(RoundControlRefusal.NOT_NEXT_ROUND),
                adapter.startRound(created.id(), HOST, 2, WHISTLE));
        assertEquals(new RoundControlResult.Refused(RoundControlRefusal.NO_SUCH_ROUND),
                adapter.startRound(created.id(), HOST, 3, WHISTLE));

        assertEquals(Optional.of(created), adapter.findByIdAndHostId(created.id(), HOST));
    }

    @Test
    void anotherHostOrAMissingGameStartsNothing() {
        GameSession created = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1)).orElseThrow();
        insertPlayer(created.id(), "Alex", 1);

        assertEquals(new RoundControlResult.NoSession(), adapter.startRound(created.id(), OTHER_HOST, 1, WHISTLE));
        assertEquals(new RoundControlResult.NoSession(), adapter.startRound(Long.MAX_VALUE, HOST, 1, WHISTLE));
        assertEquals(Optional.of(created), adapter.findByIdAndHostId(created.id(), HOST));
    }

    @Test
    void aSecondStartFindsTheRoundRunning() {
        GameSession created = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1, 2)).orElseThrow();
        insertPlayer(created.id(), "Alex", 1);
        GameSession started = adapter.startRound(created.id(), HOST, 1, WHISTLE).sessionOrThrow();

        assertEquals(new RoundControlResult.Refused(RoundControlRefusal.ROUND_RUNNING),
                adapter.startRound(created.id(), HOST, 2, WHISTLE.plusSeconds(1)));
        assertEquals(Optional.of(started), adapter.findByIdAndHostId(created.id(), HOST));
    }

    /**
     * The host removes the only player while starting the first round, and
     * the removal holds the game first: the start waits for it, then counts
     * nobody. Without the lock it would count the player and start an empty
     * round.
     */
    @Test
    void aStartWaitingBehindTheRemovalOfTheOnlyPlayerFindsNobody() throws Exception {
        GameSession game = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1)).orElseThrow();
        insertPlayer(game.id(), "Alex", 1);
        var holding = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            Future<?> removal = threads.submit(() -> new TransactionTemplate(transactionManager)
                    .executeWithoutResult(status -> {
                        sessions.findLockedByIdAndHostUserId(game.id(), HOST).orElseThrow();
                        holding.countDown();
                        awaitQuietly(release);
                        jdbc.update("UPDATE participants SET removed_at = '2026-12-07T09:59:59Z'");
                    }));
            assertTrue(holding.await(10, TimeUnit.SECONDS));

            Future<RoundControlResult> start = threads.submit(() -> adapter.startRound(game.id(), HOST, 1, WHISTLE));

            assertThrows(TimeoutException.class, () -> start.get(300, TimeUnit.MILLISECONDS),
                    "the start must wait while the removal holds the game");
            release.countDown();
            removal.get(10, TimeUnit.SECONDS);
            assertEquals(new RoundControlResult.Refused(RoundControlRefusal.NO_PLAYERS), start.get(10, TimeUnit.SECONDS));
        } finally {
            release.countDown();
            threads.shutdownNow();
        }
        assertEquals(Optional.of(game), adapter.findByIdAndHostId(game.id(), HOST));
    }

    /** Host actions on one game take turns; another game never waits. */
    @Test
    void theLockedFindMakesTheSameGameWaitButNotAnother() throws Exception {
        GameSession game = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "482915", 1)).orElseThrow();
        GameSession otherGame = adapter.createIfJoinCodeFree(launched(CONFIGURATION, "777777", 1)).orElseThrow();
        var holding = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(3);
        try {
            Future<?> holder = threads.submit(() -> new TransactionTemplate(transactionManager).execute(status -> {
                sessions.findLockedByIdAndHostUserId(game.id(), HOST).orElseThrow();
                holding.countDown();
                awaitQuietly(release);
                return null;
            }));
            assertTrue(holding.await(10, TimeUnit.SECONDS));

            Future<Boolean> sameGame = threads.submit(() -> lockAndRelease(game.id()));
            Future<Boolean> anotherGame = threads.submit(() -> lockAndRelease(otherGame.id()));

            assertTrue(anotherGame.get(10, TimeUnit.SECONDS), "another game must not wait");
            assertThrows(TimeoutException.class, () -> sameGame.get(300, TimeUnit.MILLISECONDS),
                    "the same game must wait while it is locked");
            release.countDown();
            holder.get(10, TimeUnit.SECONDS);
            assertTrue(sameGame.get(10, TimeUnit.SECONDS));
        } finally {
            release.countDown();
            threads.shutdownNow();
        }
    }

    /**
     * Locks the host's game, lets the domain change it, and writes it back in
     * one transaction, as LS-4e and LS-4f will; returns the changed game.
     */
    private HostAbsence hostAbsenceOf(long sessionId) {
        return adapter.findByIdAndHostId(sessionId, HOST).orElseThrow().hostAbsence();
    }

    /** A lobby whose host watched it and then left at this time. */
    private long awayGame(String joinCode, Instant left) {
        long id = adapter.createIfJoinCodeFree(launched(CONFIGURATION, joinCode, 1, 2)).orElseThrow().id();
        adapter.hostReturned(id, HOST);
        adapter.hostLeft(id, HOST, left);
        return id;
    }

    private GameSession change(long sessionId, UnaryOperator<GameSession> step) {
        return new TransactionTemplate(transactionManager).execute(status -> {
            GameSessionEntity entity = sessions.findLockedByIdAndHostUserId(sessionId, HOST).orElseThrow();
            GameSession changed = step.apply(GameSessionEntityMapper.toDomain(entity));
            GameSessionEntityMapper.writeProgress(changed, entity);
            return changed;
        });
    }

    private boolean lockAndRelease(long sessionId) {
        return Boolean.TRUE.equals(new TransactionTemplate(transactionManager)
                .execute(status -> sessions.findLockedByIdAndHostUserId(sessionId, HOST).isPresent()));
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private void insertPlayer(long sessionId, String nickname, int n) {
        jdbc.update("""
                INSERT INTO participants (session_id, nickname, avatar, seat_token_digest, joined_at)
                VALUES (?, ?, 'CIRCLE', ?, '2026-12-07T09:30:00Z')
                """, sessionId, nickname, "%064x".formatted(n));
    }

    private List<Long> roundIds(long sessionId) {
        return jdbc.queryForList("SELECT id FROM session_rounds WHERE session_id = ? ORDER BY round_number",
                Long.class, sessionId);
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class);
    }

    private List<List<Object>> roundRows(long sessionId) {
        return jdbc.query("""
                SELECT round_number, problem_id, time_limit_minutes, state FROM session_rounds
                WHERE session_id = ? ORDER BY round_number
                """, (rs, i) -> List.of(rs.getInt(1), rs.getLong(2), rs.getInt(3), rs.getString(4)), sessionId);
    }
}
