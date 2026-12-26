package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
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

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.JoinResult;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeat;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.RemoveResult;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.HostAbsence;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.JoinRefusal;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Lobby;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.NewParticipant;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Nickname;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatTokenDigest;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEnding;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundTiming;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;
import io.github.cellul4r.max_flow_racer.support.TestAccounts;

/**
 * Integration test against PostgreSQL. The class is not transactional, so every
 * adapter call runs and commits in its own transaction, as in production.
 * Sessions and the players a test only needs to exist are inserted with SQL.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(JpaParticipantPersistenceAdapter.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaParticipantPersistenceAdapterTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    /** The host of both games. */
    private static final long HOST = 42;
    private static final JoinCode PIN = new JoinCode("482915");
    private static final JoinCode OTHER_PIN = new JoinCode("777777");
    private static final Instant JOINED = Instant.parse("2026-12-03T10:15:30Z");
    private static final Instant REMOVED = Instant.parse("2026-12-03T10:20:00Z");
    private static final Instant NOW = Instant.parse("2026-12-03T15:00:00Z");

    /** The adapter reads the time from the application's clock; here it stands still. */
    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    private JpaParticipantPersistenceAdapter adapter;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private long session;
    private long otherSession;

    @BeforeEach
    void launchTwoSessions() {
        TestAccounts.withIds(jdbc, HOST);
        session = launch(PIN, "Friday race");
        otherSession = launch(OTHER_PIN, "Monday race");
    }

    @AfterEach
    void deleteAllRows() {
        jdbc.execute("TRUNCATE participants, session_rounds, game_sessions, graph_problems RESTART IDENTITY CASCADE");
    }

    @Test
    void aJoinSavesTheSeatAndReturnsItWithItsNewId() {
        NewParticipant alex = seat("Alex", 1);

        JoinResult result = adapter.join(PIN, alex);

        long id = jdbc.queryForObject("SELECT id FROM participants", Long.class);
        assertTrue(id > 0);
        assertEquals(new JoinResult.Joined(alex.withIds(id, session)), result);
        assertEquals(List.of("%064x".formatted(1), "STAR", "true"), jdbc.queryForObject("""
                SELECT seat_token_digest, avatar, (removed_at IS NULL)::text FROM participants
                """, (rs, i) -> List.of(rs.getString(1), rs.getString(2), rs.getString(3))));
    }

    @Test
    void aTakenNicknameIsRefusedInAnyCaseAndNothingIsSaved() {
        joined(PIN, seat("Alex", 1));

        assertEquals(new JoinResult.Refused(JoinRefusal.NICKNAME_TAKEN), adapter.join(PIN, seat("aLEX", 2)));
        assertEquals(1, activePlayers(session));
    }

    @Test
    void aStartedGameRefusesNewPlayersAndSavesNothing() {
        setState(session, SessionState.IN_ROUND);

        assertEquals(new JoinResult.Refused(JoinRefusal.ALREADY_STARTED), adapter.join(PIN, seat("Alex", 1)));
        assertEquals(0, activePlayers(session));
    }

    @Test
    void aFullGameRefusesTheNextPlayerAndSavesNothing() {
        insertPlayers(session, Lobby.CAPACITY);

        assertEquals(new JoinResult.Refused(JoinRefusal.FULL), adapter.join(PIN, seat("Alex", 100)));
        assertEquals(Lobby.CAPACITY, activePlayers(session));
    }

    @Test
    void anUnknownOrFinishedCodeHasNoOpenSession() {
        assertEquals(new JoinResult.NoOpenSession(), adapter.join(new JoinCode("000000"), seat("Alex", 1)));

        setState(session, SessionState.FINISHED);

        assertEquals(new JoinResult.NoOpenSession(), adapter.join(PIN, seat("Alex", 2)));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM participants", Long.class));
    }

    @Test
    void theOpenLobbyHasOnlyItsOwnActivePlayersNicknames() {
        joined(PIN, seat("Alex", 1));
        Participant bo = joined(PIN, seat("Bo", 2));
        joined(OTHER_PIN, seat("Cy", 3));
        adapter.removeFromLobby(session, HOST, bo.id(), REMOVED);

        assertEquals(Optional.of(new Lobby(session, SessionState.LOBBY, List.of(new Nickname("Alex")))),
                adapter.findOpenLobby(PIN));
    }

    @Test
    void theOpenLobbyKeepsAStartedGamesStateAndHidesAFinishedOne() {
        setState(session, SessionState.IN_ROUND);
        setState(otherSession, SessionState.FINISHED);

        assertEquals(Optional.of(new Lobby(session, SessionState.IN_ROUND, List.of())), adapter.findOpenLobby(PIN));
        assertEquals(Optional.empty(), adapter.findOpenLobby(OTHER_PIN));
        assertEquals(Optional.empty(), adapter.findOpenLobby(new JoinCode("000000")));
    }

    @Test
    void aSeatIsFoundByItsDigestWithItsGamesTitleStateAndRounds() {
        Participant alex = joined(PIN, seat("Alex", 1));
        setState(session, SessionState.BETWEEN_ROUNDS);
        long problem = jdbc.queryForObject("""
                INSERT INTO graph_problems (owner_user_id, difficulty, generation_seed, generator_version,
                                            reference_max_flow)
                VALUES (42, 'MEDIUM', 1, 'v1', 5) RETURNING id
                """, Long.class);
        jdbc.update("""
                INSERT INTO session_rounds (session_id, round_number, problem_id, time_limit_minutes, state,
                                            countdown_started_at, started_at, deadline_at, ended_at, end_reason)
                VALUES (?, 1, ?, 5, 'ENDED', '2026-12-03T10:30:00Z', '2026-12-03T10:30:05Z',
                        '2026-12-03T10:35:05Z', '2026-12-03T10:32:00Z', 'HOST'),
                       (?, 2, ?, 10, 'PENDING', NULL, NULL, NULL, NULL, NULL)
                """, session, problem, session, problem);
        var times = new RoundTiming(Instant.parse("2026-12-03T10:30:00Z"), Instant.parse("2026-12-03T10:30:05Z"),
                Instant.parse("2026-12-03T10:35:05Z"));
        var ending = new RoundEnding(Instant.parse("2026-12-03T10:32:00Z"), RoundEndReason.HOST);
        List<SessionRound> rounds = List.of(
                new SessionRound(1, problem, 5, RoundState.ENDED, Optional.of(times), Optional.of(ending)),
                SessionRound.pending(2, problem, 10));

        assertEquals(Optional.of(new PlayerSeat(alex, "Friday race", SessionState.BETWEEN_ROUNDS, rounds,
                        HostAbsence.none(), Optional.empty())),
                adapter.findActiveSeat(digest(1)));
        assertEquals(Optional.empty(), adapter.findActiveSeat(digest(2)));
    }

    @Test
    void aRemovedSeatIsNoLongerFound() {
        Participant alex = joined(PIN, seat("Alex", 1));

        adapter.removeFromLobby(session, HOST, alex.id(), REMOVED);

        assertEquals(Optional.empty(), adapter.findActiveSeat(digest(1)));
    }

    /** LS-7e: results stay readable for an hour after the game, however it ended; then the seat stops working. */
    @ParameterizedTest
    @EnumSource(GameEndReason.class)
    void aFinishedGamesSeatIsFoundForLessThanAnHour(GameEndReason reason) {
        Participant alex = joined(PIN, seat("Alex", 1));

        finish(session, NOW.minus(Duration.ofHours(1)).plusMillis(1), reason);
        assertEquals(Optional.of(alex), adapter.findActiveSeat(digest(1)).map(PlayerSeat::participant));

        finish(session, NOW.minus(Duration.ofHours(1)), reason);
        assertEquals(Optional.empty(), adapter.findActiveSeat(digest(1)));
    }

    /** LS-7f: what a page needs to say "Waiting for the host…", or why the game ended. */
    @Test
    void aSeatCarriesItsGamesHostAbsenceAndEndReason() {
        joined(PIN, seat("Alex", 1));
        Instant left = NOW.minus(Duration.ofMinutes(3));
        jdbc.update("UPDATE game_sessions SET host_disconnected_at = ? WHERE id = ?", Timestamp.from(left), session);
        PlayerSeat waiting = adapter.findActiveSeat(digest(1)).orElseThrow();
        assertEquals(HostAbsence.since(left), waiting.hostAbsence());
        assertEquals(Optional.empty(), waiting.endReason());

        finish(session, NOW, GameEndReason.HOST_LEFT);
        assertEquals(Optional.of(GameEndReason.HOST_LEFT), adapter.findActiveSeat(digest(1)).orElseThrow().endReason());
    }

    /** LS-7e: only the game's end starts the hour, never its age. */
    @Test
    void anUnfinishedGamesSeatIsFoundHoweverOldTheGameIs() {
        Participant alex = joined(PIN, seat("Alex", 1));
        joined(OTHER_PIN, seat("Bo", 2));
        finish(otherSession, NOW.minus(Duration.ofHours(4)), GameEndReason.COMPLETED);
        jdbc.update("UPDATE game_sessions SET launched_at = launched_at - INTERVAL '30 days' WHERE id = ?", session);

        assertEquals(Optional.of(alex), adapter.findActiveSeat(digest(1)).map(PlayerSeat::participant));
        assertEquals(Optional.empty(), adapter.findActiveSeat(digest(2)), "another game's end ends only its own seats");
    }

    @Test
    void changingAnAvatarChangesOnlyThatActiveSeat() {
        Participant alex = joined(PIN, seat("Alex", 1));
        Participant bo = joined(PIN, seat("Bo", 2));
        Participant cy = joined(PIN, seat("Cy", 3));
        adapter.removeFromLobby(session, HOST, cy.id(), REMOVED);

        adapter.changeAvatar(alex.id(), Avatar.CROSS);
        adapter.changeAvatar(cy.id(), Avatar.CIRCLE);

        assertEquals(List.of(alex.withAvatar(Avatar.CROSS), bo), adapter.findActiveBySession(session));
        assertEquals("STAR", jdbc.queryForObject("SELECT avatar FROM participants WHERE id = ?", String.class,
                cy.id()));
    }

    @Test
    void theActivePlayersComeInJoinOrderWithoutRemovedOrOtherGamesPlayers() {
        Participant late = joined(PIN, seat("Late", 1, 30));
        Participant early = joined(PIN, seat("Early", 2, 10));
        Participant removed = joined(PIN, seat("Gone", 3, 20));
        joined(OTHER_PIN, seat("Elsewhere", 4, 5));
        adapter.removeFromLobby(session, HOST, removed.id(), REMOVED);

        assertEquals(List.of(early, late), adapter.findActiveBySession(session));
        assertEquals(List.of(), adapter.findActiveBySession(Long.MAX_VALUE));
    }

    @Test
    void playersWhoJoinedAtTheSameMomentComeInIdOrder() {
        Participant first = joined(PIN, seat("First", 1, 0));
        Participant second = joined(PIN, seat("Second", 2, 0));

        assertEquals(List.of(first, second), adapter.findActiveBySession(session));
    }

    @Test
    void removingAPlayerMarksTheTimeOnceAndOnlyInTheirOwnGame() {
        Participant alex = joined(PIN, seat("Alex", 1));
        Participant cy = joined(OTHER_PIN, seat("Cy", 2));

        assertEquals(RemoveResult.REMOVED, adapter.removeFromLobby(session, HOST, alex.id(), REMOVED));
        assertEquals(RemoveResult.NO_PLAYER,
                adapter.removeFromLobby(session, HOST, alex.id(), REMOVED.plusSeconds(60)));
        assertEquals(RemoveResult.NO_PLAYER, adapter.removeFromLobby(session, HOST, cy.id(), REMOVED));
        assertEquals(RemoveResult.NO_PLAYER, adapter.removeFromLobby(session, HOST, Long.MAX_VALUE, REMOVED));

        assertEquals(REMOVED, jdbc.queryForObject("SELECT removed_at FROM participants WHERE id = ?",
                Timestamp.class, alex.id()).toInstant());
        assertEquals(List.of(cy), adapter.findActiveBySession(otherSession));
    }

    @Test
    void anotherHostsOrAMissingGameRemovesNobody() {
        Participant alex = joined(PIN, seat("Alex", 1));

        assertEquals(RemoveResult.NO_SESSION, adapter.removeFromLobby(session, HOST + 1, alex.id(), REMOVED));
        assertEquals(RemoveResult.NO_SESSION, adapter.removeFromLobby(Long.MAX_VALUE, HOST, alex.id(), REMOVED));
        assertEquals(List.of(alex), adapter.findActiveBySession(session));
    }

    @Test
    void aStartedGameRemovesNobody() {
        Participant alex = joined(PIN, seat("Alex", 1));
        setState(session, SessionState.IN_ROUND);

        assertEquals(RemoveResult.NOT_IN_LOBBY, adapter.removeFromLobby(session, HOST, alex.id(), REMOVED));
        assertEquals(List.of(alex), adapter.findActiveBySession(session));
    }

    @Test
    void leavingTheLobbyMarksTheTimeOnceAndOnlyInThePlayersOwnGame() {
        Participant alex = joined(PIN, seat("Alex", 1));
        Participant cy = joined(OTHER_PIN, seat("Cy", 2));

        assertTrue(adapter.leaveLobby(session, alex.id(), REMOVED));
        assertFalse(adapter.leaveLobby(session, alex.id(), REMOVED.plusSeconds(60)));
        assertFalse(adapter.leaveLobby(session, cy.id(), REMOVED));
        assertFalse(adapter.leaveLobby(Long.MAX_VALUE, cy.id(), REMOVED));

        assertEquals(REMOVED, jdbc.queryForObject("SELECT removed_at FROM participants WHERE id = ?",
                Timestamp.class, alex.id()).toInstant());
        assertEquals(List.of(), adapter.findActiveBySession(session));
        assertEquals(List.of(cy), adapter.findActiveBySession(otherSession));
    }

    @ParameterizedTest
    @EnumSource(value = SessionState.class, names = "LOBBY", mode = EnumSource.Mode.EXCLUDE)
    void nobodyLeavesAGameThatHasStarted(SessionState state) {
        Participant alex = joined(PIN, seat("Alex", 1));
        setState(session, state);

        assertFalse(adapter.leaveLobby(session, alex.id(), REMOVED));

        assertEquals(List.of(alex), adapter.findActiveBySession(session));
    }

    @Test
    void aRemovedPlayersPlaceAndNicknameAreFreeAgain() {
        insertPlayers(session, Lobby.CAPACITY - 1);
        Participant alex = joined(PIN, seat("Alex", 100));
        assertEquals(new JoinResult.Refused(JoinRefusal.FULL), adapter.join(PIN, seat("Bo", 101)));

        adapter.removeFromLobby(session, HOST, alex.id(), REMOVED);

        assertInstanceOf(JoinResult.Joined.class, adapter.join(PIN, seat("ALEX", 102)));
        assertEquals(Lobby.CAPACITY, activePlayers(session));
    }

    /**
     * The race for the last place, made deterministic. Another transaction
     * holds the session row's lock, as a join in progress does, and takes the
     * last place. The join below must wait for it, then see that place taken.
     * Without the lock it would count 24 players, finish at once, and make 26.
     */
    @Test
    void aJoinWaitsForTheSessionLockAndThenSeesTheLastPlaceTaken() throws Exception {
        insertPlayers(session, Lobby.CAPACITY - 1);

        JoinResult result = waitsForTheLockHolder(() -> insertPlayer(session, "Holder", 99),
                () -> adapter.join(PIN, seat("Late", 100)));

        assertEquals(new JoinResult.Refused(JoinRefusal.FULL), result);
        assertEquals(Lobby.CAPACITY, activePlayers(session));
    }

    /** The host starts the first round while a player is joining: the join waits, then finds the game started. */
    @Test
    void aJoinWaitingBehindAStartFindsTheGameStarted() throws Exception {
        JoinResult result = waitsForTheLockHolder(() -> setState(session, SessionState.IN_ROUND),
                () -> adapter.join(PIN, seat("Late", 100)));

        assertEquals(new JoinResult.Refused(JoinRefusal.ALREADY_STARTED), result);
        assertEquals(0, activePlayers(session));
    }

    /** The host starts the first round while removing a player: the removal waits, then removes nobody. */
    @Test
    void aRemovalWaitingBehindAStartRemovesNobody() throws Exception {
        Participant alex = joined(PIN, seat("Alex", 1));

        RemoveResult result = waitsForTheLockHolder(() -> setState(session, SessionState.IN_ROUND),
                () -> adapter.removeFromLobby(session, HOST, alex.id(), REMOVED));

        assertEquals(RemoveResult.NOT_IN_LOBBY, result);
        assertEquals(List.of(alex), adapter.findActiveBySession(session));
    }

    /** The host starts the first round while a player leaves for another game: they stay in the started game. */
    @Test
    void leavingBehindAStartChangesNothing() throws Exception {
        Participant alex = joined(PIN, seat("Alex", 1));

        boolean left = waitsForTheLockHolder(() -> setState(session, SessionState.IN_ROUND),
                () -> adapter.leaveLobby(session, alex.id(), REMOVED));

        assertFalse(left);
        assertEquals(List.of(alex), adapter.findActiveBySession(session));
    }

    /**
     * Another transaction locks the session's row, as a join or a round start
     * in progress does, and then does {@code holderWork}. The {@code waiter}
     * must wait for it to commit, and only then give its answer.
     */
    private <T> T waitsForTheLockHolder(Runnable holderWork, Callable<T> waiter) throws Exception {
        var holding = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            Future<?> holder = threads.submit(() -> new TransactionTemplate(transactionManager)
                    .executeWithoutResult(status -> {
                        jdbc.queryForObject("SELECT id FROM game_sessions WHERE id = ? FOR NO KEY UPDATE",
                                Long.class, session);
                        holding.countDown();
                        awaitQuietly(release);
                        holderWork.run();
                    }));
            assertTrue(holding.await(10, TimeUnit.SECONDS));

            Future<T> waiting = threads.submit(waiter);

            assertThrows(TimeoutException.class, () -> waiting.get(300, TimeUnit.MILLISECONDS),
                    "it must wait while another transaction holds the session");
            release.countDown();
            holder.get(10, TimeUnit.SECONDS);
            return waiting.get(10, TimeUnit.SECONDS);
        } finally {
            release.countDown();
            threads.shutdownNow();
        }
    }

    private Participant joined(JoinCode code, NewParticipant seat) {
        return adapter.join(code, seat).participantOrThrow();
    }

    private static NewParticipant seat(String nickname, int n) {
        return seat(nickname, n, n);
    }

    private static NewParticipant seat(String nickname, int n, int secondsAfterStart) {
        return new NewParticipant(new Nickname(nickname), Avatar.STAR, digest(n), JOINED.plusSeconds(secondsAfterStart));
    }

    private static SeatTokenDigest digest(int n) {
        return new SeatTokenDigest("%064x".formatted(n));
    }

    private long launch(JoinCode code, String title) {
        return jdbc.queryForObject("""
                INSERT INTO game_sessions (host_user_id, join_code, title, difficulty, mode, penalties_enabled,
                                           spectating_enabled, state, launched_at)
                VALUES (42, ?, ?, 'MEDIUM', 'CHALLENGE', true, false, 'LOBBY', '2026-12-03T10:00:00Z')
                RETURNING id
                """, Long.class, code.value(), title);
    }

    /**
     * V5 gives a FINISHED game, and only a FINISHED game, an end time. A game
     * finished without playing its rounds is one whose host left at launch and
     * never came back, so V6 and GameSession want it HOST_LEFT.
     */
    private void setState(long sessionId, SessionState state) {
        boolean finished = state == SessionState.FINISHED;
        jdbc.update("""
                UPDATE game_sessions SET state = ?, ended_at = CASE WHEN ? THEN launched_at END,
                    end_reason = CASE WHEN ? THEN 'HOST_LEFT' END,
                    host_disconnected_at = CASE WHEN ? THEN launched_at END
                WHERE id = ?
                """, state.name(), finished, finished, finished, sessionId);
    }

    private void finish(long sessionId, Instant endedAt, GameEndReason reason) {
        jdbc.update("""
                UPDATE game_sessions SET state = 'FINISHED', ended_at = ?, end_reason = ?,
                    host_disconnected_at = launched_at
                WHERE id = ?
                """, Timestamp.from(endedAt), reason.name(), sessionId);
    }

    /** Players who only need to exist, numbered from 1000 so they never clash with a test's own. */
    private void insertPlayers(long sessionId, int count) {
        IntStream.rangeClosed(1, count).forEach(n -> insertPlayer(sessionId, "Player " + n, 1000 + n));
    }

    private void insertPlayer(long sessionId, String nickname, int n) {
        jdbc.update("""
                INSERT INTO participants (session_id, nickname, avatar, seat_token_digest, joined_at)
                VALUES (?, ?, 'CIRCLE', ?, '2026-12-03T10:15:00Z')
                """, sessionId, nickname, "%064x".formatted(n));
    }

    private long activePlayers(long sessionId) {
        return jdbc.queryForObject("SELECT count(*) FROM participants WHERE session_id = ? AND removed_at IS NULL",
                Long.class, sessionId);
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
