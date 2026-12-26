package io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.network;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.solution;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayedAttempts.A;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayedAttempts.B;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayedAttempts.C;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayedAttempts.D;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayedAttempts.NOW;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayedAttempts.RIGHT;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayedAttempts.WRONG_FLOW;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayedAttempts.assertSameState;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayedAttempts.newId;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayedAttempts.perform;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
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

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.RoundClosedException;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.AttemptKey;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundProblem;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundProblemGateway;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptResult;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayedAttempts;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayedAttempts.Played;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.AttemptCommand;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.MoveToStep;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RedoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RestartAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitFinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.UndoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.gameplay.JpaRoundDoorAdapter;
import io.github.cellul4r.max_flow_racer.support.TestAccounts;

/**
 * Integration test against PostgreSQL. The class is not transactional, so
 * every save and load runs and commits in its own transaction, as in
 * production. Games, rounds, and players are inserted with SQL. The round
 * lookup is a stand-in ({@link TestRoundProblems}); the real one is covered
 * by JpaRoundProblemAdapterTest. The round door is live-session's real
 * adapter, because racing a save against the round's end is about the round
 * row's lock; ending a round (LS-4f) is simulated in SQL.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import({ JpaPlayerAttemptPersistenceAdapter.class, JpaRoundDoorAdapter.class,
        JpaPlayerAttemptPersistenceAdapterTest.Beans.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaPlayerAttemptPersistenceAdapterTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    static final Instant FIRST_SAVE = Instant.parse("2026-12-07T10:00:00Z");
    static final Instant LATER = Instant.parse("2026-12-07T10:03:00Z");

    /** A server clock the tests can move. */
    static final class TestClock extends Clock {
        private volatile Instant now = FIRST_SAVE;

        void set(Instant time) {
            now = time;
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            throw new UnsupportedOperationException();
        }
    }

    /**
     * The round lookup stand-in: the fixture network in every round, with the
     * mode of the round's game. The adapter calls it in the middle of a load,
     * after reading the attempt row and before reading its steps and commands,
     * so a test can make something happen at exactly that moment.
     */
    static final class TestRoundProblems implements RoundProblemGateway {
        private final JdbcTemplate jdbc;
        private volatile Runnable duringNextLookup = () -> { };

        TestRoundProblems(JdbcTemplate jdbc) {
            this.jdbc = jdbc;
        }

        /** Runs {@code action} inside the next lookup only. */
        void duringNextLookup(Runnable action) {
            duringNextLookup = action;
        }

        void reset() {
            duringNextLookup = () -> { };
        }

        @Override
        public Optional<RoundProblem> find(long roundId) {
            Runnable action = duringNextLookup;
            reset();
            action.run();
            return jdbc.query("""
                    SELECT s.mode FROM session_rounds r JOIN game_sessions s ON s.id = r.session_id WHERE r.id = ?
                    """, rows -> rows.next()
                    ? Optional.of(new RoundProblem(network(), GameMode.valueOf(rows.getString(1))))
                    : Optional.<RoundProblem>empty(), roundId);
        }
    }

    @TestConfiguration
    static class Beans {
        @Bean
        TestClock clock() {
            return new TestClock();
        }

        @Bean
        TestRoundProblems roundProblems(JdbcTemplate jdbc) {
            return new TestRoundProblems(jdbc);
        }
    }

    @Autowired
    private JpaPlayerAttemptPersistenceAdapter adapter;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TestClock clock;

    @Autowired
    private TestRoundProblems roundProblems;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private long challengeRound;
    private long otherChallengeRound;
    private long guidedRound;
    private long alex;
    private long sam;
    private long kim;

    /** A Challenge game with two rounds and players Alex and Sam, and a Guided game with one round and Kim. */
    @BeforeEach
    void insertTwoGames() {
        TestAccounts.withIds(jdbc, 42);
        clock.set(FIRST_SAVE);
        long problem = jdbc.queryForObject("""
                INSERT INTO graph_problems (owner_user_id, difficulty, generation_seed, generator_version,
                                            reference_max_flow)
                VALUES (42, 'EASY', 1, 'v1', 5) RETURNING id
                """, Long.class);
        long challengeGame = game("482915", GameMode.CHALLENGE);
        challengeRound = round(challengeGame, 1, problem);
        otherChallengeRound = round(challengeGame, 2, problem);
        alex = player(challengeGame, "Alex", 1);
        sam = player(challengeGame, "Sam", 2);
        long guidedGame = game("777777", GameMode.GUIDED);
        guidedRound = round(guidedGame, 1, problem);
        kim = player(guidedGame, "Kim", 3);
    }

    @AfterEach
    void deleteAllRows() {
        roundProblems.reset();
        jdbc.execute("""
                TRUNCATE attempt_commands, augmentation_steps, player_attempts, participants, session_rounds,
                         game_sessions, graph_problems RESTART IDENTITY CASCADE
                """);
    }

    /** The shared shapes, except "Start only": an attempt is saved only after its first action. */
    static Stream<Named<Played>> savedShapes() {
        return PlayedAttempts.shapes().filter(shape -> shape.getPayload().play().revision() > 0);
    }

    /** The whole attempt in one save from revision 0, so every row is written at once. */
    @ParameterizedTest
    @MethodSource("savedShapes")
    void everyShapeComesBackExactly(Played played) {
        PlayerAttempt original = played.play();
        AttemptKey key = keyFor(played.mode());

        assertTrue(adapter.saveIfRevisionMatches(key, 0, original));

        assertSameState(original, adapter.findByKey(key).orElseThrow());
    }

    /** Saved the way the runner saves: load, one action, save from the loaded revision. */
    @Test
    void anAttemptSavedOneActionAtATimeComesBackTheSame() {
        AttemptKey key = keyFor(GameMode.CHALLENGE);
        PlayerAttempt twin = PlayerAttempt.start(network(), GameMode.CHALLENGE);
        List<Function<PlayerAttempt, AttemptCommand>> actions = List.of(
                attempt -> submit(attempt, A),
                attempt -> submit(attempt, B),
                attempt -> new UndoAugmentation(newId(), attempt.revision()),
                attempt -> submit(attempt, C),
                attempt -> new MoveToStep(newId(), attempt.revision(), Optional.empty()),
                attempt -> new RedoAugmentation(newId(), attempt.revision()),
                attempt -> new RestartAttempt(newId(), attempt.revision()),
                attempt -> submit(attempt, D),
                attempt -> new SubmitFinalAnswer(newId(), attempt.revision(), attempt.head(), WRONG_FLOW));

        for (var action : actions) {
            AttemptCommand command = action.apply(twin);
            assertEquals(perform(twin, command), act(key, GameMode.CHALLENGE, command));
        }

        assertSameState(twin, adapter.findByKey(key).orElseThrow());
        assertEquals(9, count("attempt_commands"), "one row per action");
        assertEquals(4, count("augmentation_steps"), "one row per Submit, the abandoned B included");
    }

    @Test
    void aRetryAfterAReloadGetsTheSameReplyAndAddsNoRows() {
        AttemptKey key = keyFor(GameMode.CHALLENGE);
        var first = new SubmitAugmentation(newId(), 0, Optional.empty(), A);
        AttemptResult reply = act(key, GameMode.CHALLENGE, first);

        assertEquals(reply, act(key, GameMode.CHALLENGE, first));

        assertEquals(1, adapter.findByKey(key).orElseThrow().revision());
        assertEquals(1, count("attempt_commands"));
        assertEquals(1, count("augmentation_steps"));
    }

    /** Two requests loaded revision 1; the first to save wins, and the other writes nothing. */
    @Test
    void aSaveFromAnOldRevisionReturnsFalseAndWritesNothing() {
        AttemptKey key = keyFor(GameMode.CHALLENGE);
        act(key, GameMode.CHALLENGE, new SubmitAugmentation(newId(), 0, Optional.empty(), A));
        PlayerAttempt winner = adapter.findByKey(key).orElseThrow();
        PlayerAttempt loser = adapter.findByKey(key).orElseThrow();
        perform(winner, submit(winner, B));
        perform(loser, submit(loser, C));

        assertTrue(adapter.saveIfRevisionMatches(key, 1, winner));
        assertFalse(adapter.saveIfRevisionMatches(key, 1, loser));

        assertSameState(winner, adapter.findByKey(key).orElseThrow());
        assertEquals(2, count("attempt_commands"));
        assertEquals(2, count("augmentation_steps"));
    }

    @Test
    void aSecondFirstSaveReturnsFalseAndWritesNothing() {
        AttemptKey key = keyFor(GameMode.CHALLENGE);
        PlayerAttempt first = played(A);
        PlayerAttempt second = played(C);

        assertTrue(adapter.saveIfRevisionMatches(key, 0, first));
        assertFalse(adapter.saveIfRevisionMatches(key, 0, second));

        assertSameState(first, adapter.findByKey(key).orElseThrow());
        assertEquals(1, count("player_attempts"));
        assertEquals(1, count("attempt_commands"));
    }

    /**
     * Two saves from revision 1 at the same moment: the second waits for the
     * first to commit, then finds the revision moved and writes nothing.
     */
    @Test
    void aSaveRacingAnotherFromTheSameRevisionWaitsThenLoses() throws Exception {
        AttemptKey key = keyFor(GameMode.CHALLENGE);
        act(key, GameMode.CHALLENGE, new SubmitAugmentation(newId(), 0, Optional.empty(), A));
        PlayerAttempt winner = adapter.findByKey(key).orElseThrow();
        PlayerAttempt loser = adapter.findByKey(key).orElseThrow();
        perform(winner, submit(winner, B));
        perform(loser, submit(loser, C));

        boolean lost = race(() -> adapter.saveIfRevisionMatches(key, 1, winner),
                () -> adapter.saveIfRevisionMatches(key, 1, loser));

        assertFalse(lost);
        assertSameState(winner, adapter.findByKey(key).orElseThrow());
        assertEquals(2, count("attempt_commands"));
        assertEquals(2, count("augmentation_steps"));
    }

    /** Two first actions at the same moment: one attempt row, and the second save returns false. */
    @Test
    void aFirstSaveRacingAnotherWaitsThenLoses() throws Exception {
        AttemptKey key = keyFor(GameMode.CHALLENGE);
        PlayerAttempt first = played(A);
        PlayerAttempt second = played(C);

        boolean lost = race(() -> adapter.saveIfRevisionMatches(key, 0, first),
                () -> adapter.saveIfRevisionMatches(key, 0, second));

        assertFalse(lost);
        assertSameState(first, adapter.findByKey(key).orElseThrow());
        assertEquals(1, count("player_attempts"));
        assertEquals(1, count("attempt_commands"));
    }

    @Test
    void finalAnswersAreStoredAsCommandsWithTheirVerdict() {
        AttemptKey key = keyFor(GameMode.GUIDED);
        PlayerAttempt twin = PlayerAttempt.start(network(), GameMode.GUIDED);
        for (AugmentationMove move : solution()) {
            AttemptCommand command = submit(twin, move);
            perform(twin, command);
            act(key, GameMode.GUIDED, command);
        }

        act(key, GameMode.GUIDED, answer(twin, WRONG_FLOW));

        assertEquals(List.of("SOLVING", "FLOW"), lastVerdict());
        assertEquals(Map.of("status", "SOLVING", "incorrect_final_submissions", 1), attemptCounters());

        act(key, GameMode.GUIDED, answer(twin, RIGHT));

        assertEquals(List.of("VERIFIED_FINISHED", "none"), lastVerdict());
        assertEquals(Map.of("status", "VERIFIED_FINISHED", "incorrect_final_submissions", 1), attemptCounters());
        assertEquals(Timestamp.from(NOW), jdbc.queryForObject(
                "SELECT verified_finished_at FROM player_attempts", Timestamp.class), "the time the answer was marked");
    }

    @Test
    void anotherPlayersOrAnotherRoundsAttemptLoadsEmpty() {
        act(new AttemptKey(challengeRound, alex), GameMode.CHALLENGE,
                new SubmitAugmentation(newId(), 0, Optional.empty(), A));

        assertEquals(Optional.empty(), adapter.findByKey(new AttemptKey(challengeRound, sam)));
        assertEquals(Optional.empty(), adapter.findByKey(new AttemptKey(otherChallengeRound, alex)));
        assertTrue(adapter.findByKey(new AttemptKey(challengeRound, alex)).isPresent());
    }

    /** Undo, a new line, and Restart only add rows; the abandoned step B stays as it was (NFR-017). */
    @Test
    void savedStepsAndCommandsNeverChange() {
        AttemptKey key = keyFor(GameMode.CHALLENGE);
        act(key, GameMode.CHALLENGE, new SubmitAugmentation(newId(), 0, Optional.empty(), A));
        actOnLoaded(key, attempt -> submit(attempt, B));
        List<String> stepsBefore = rows("augmentation_steps");
        List<String> commandsBefore = rows("attempt_commands");

        actOnLoaded(key, attempt -> new UndoAugmentation(newId(), attempt.revision()));
        actOnLoaded(key, attempt -> submit(attempt, C));
        actOnLoaded(key, attempt -> new RestartAttempt(newId(), attempt.revision()));

        List<String> stepsAfter = rows("augmentation_steps");
        List<String> commandsAfter = rows("attempt_commands");
        assertEquals(stepsBefore, stepsAfter.subList(0, 2));
        assertEquals(commandsBefore, commandsAfter.subList(0, 2));
        assertEquals(3, stepsAfter.size(), "one step added");
        assertEquals(5, commandsAfter.size(), "three commands added");
    }

    @Test
    void theCreationTimeStaysAndEachSaveRecordsTheServerTime() {
        AttemptKey key = keyFor(GameMode.CHALLENGE);
        act(key, GameMode.CHALLENGE, new SubmitAugmentation(newId(), 0, Optional.empty(), A));
        clock.set(LATER);

        actOnLoaded(key, attempt -> submit(attempt, B));

        assertEquals(List.of(Timestamp.from(FIRST_SAVE), Timestamp.from(LATER)), jdbc.queryForObject(
                "SELECT created_at, updated_at FROM player_attempts",
                (row, i) -> List.of(row.getTimestamp(1), row.getTimestamp(2))));
        assertEquals(List.of(Timestamp.from(FIRST_SAVE), Timestamp.from(LATER)), jdbc.queryForList(
                "SELECT accepted_at FROM attempt_commands ORDER BY resulting_revision", Timestamp.class));
    }

    /**
     * A load reads the attempt row, then its steps and commands. Here another
     * request's save commits in between. The load must still see one moment:
     * the attempt at revision 1 with its one action, not revision 1's attempt
     * row with revision 2's action, which would not fit together. The next
     * load sees the new action.
     */
    @Test
    void aLoadSeesOneMomentEvenWhenASaveCommitsHalfwayThrough() {
        AttemptKey key = keyFor(GameMode.CHALLENGE);
        act(key, GameMode.CHALLENGE, new SubmitAugmentation(newId(), 0, Optional.empty(), A));
        PlayerAttempt atRevisionOne = adapter.findByKey(key).orElseThrow();
        PlayerAttempt atRevisionTwo = adapter.findByKey(key).orElseThrow();
        perform(atRevisionTwo, submit(atRevisionTwo, B));
        ExecutorService otherRequest = Executors.newSingleThreadExecutor();
        try {
            roundProblems.duringNextLookup(() -> assertTrue(waitFor(otherRequest.submit(
                    () -> adapter.saveIfRevisionMatches(key, 1, atRevisionTwo))), "the other save commits"));

            PlayerAttempt loaded = adapter.findByKey(key).orElseThrow();

            assertSameState(atRevisionOne, loaded);
        } finally {
            otherRequest.shutdownNow();
        }
        assertSameState(atRevisionTwo, adapter.findByKey(key).orElseThrow());
    }

    /** Rows the code never writes mean a broken database, not a player error. */
    @Test
    void aDamagedRowFailsToLoadNamingTheAttempt() {
        AttemptKey key = keyFor(GameMode.CHALLENGE);
        act(key, GameMode.CHALLENGE, new SubmitAugmentation(newId(), 0, Optional.empty(), A));
        jdbc.update("UPDATE augmentation_steps SET edits = '[{\"edge\": 99, \"direction\": \"FORWARD\", \"capacity\": 1}]'");

        var failure = assertThrows(IllegalStateException.class, () -> adapter.findByKey(key));

        assertEquals("Saved attempt 1 (round " + challengeRound + ", player " + alex + ") could not be loaded",
                failure.getMessage());
    }

    // ---- helpers ----

    /** What AttemptActionRunner does: load the attempt or start one, act, and save only if the revision moved. */
    private AttemptResult act(AttemptKey key, GameMode mode, AttemptCommand command) {
        PlayerAttempt attempt = adapter.findByKey(key).orElseGet(() -> PlayerAttempt.start(network(), mode));
        long loaded = attempt.revision();
        AttemptResult reply = perform(attempt, command);
        if (attempt.revision() != loaded) {
            assertTrue(adapter.saveIfRevisionMatches(key, loaded, attempt));
        }
        return reply;
    }

    /** {@link #act} with a command made from the saved attempt's current revision and head. */
    private void actOnLoaded(AttemptKey key, Function<PlayerAttempt, AttemptCommand> commandFor) {
        act(key, GameMode.CHALLENGE, commandFor.apply(adapter.findByKey(key).orElseThrow()));
    }

    /**
     * Runs {@code first} in a transaction held open until {@code second} has
     * been waiting for a while, then commits it; returns what {@code second}
     * returned.
     */
    private boolean race(java.util.function.BooleanSupplier first, java.util.function.BooleanSupplier second)
            throws Exception {
        var holding = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> holder = threads.submit(() -> new TransactionTemplate(transactionManager).execute(status -> {
                boolean saved = first.getAsBoolean();
                holding.countDown();
                awaitQuietly(release);
                return saved;
            }));
            assertTrue(holding.await(10, TimeUnit.SECONDS));

            Future<Boolean> waiting = threads.submit(second::getAsBoolean);

            assertThrows(TimeoutException.class, () -> waiting.get(300, TimeUnit.MILLISECONDS),
                    "the second save must wait while the first is not yet committed");
            release.countDown();
            assertTrue(holder.get(10, TimeUnit.SECONDS));
            return waiting.get(10, TimeUnit.SECONDS);
        } finally {
            release.countDown();
            threads.shutdownNow();
        }
    }

    @Test
    void aFirstSaveIntoAnEndedRoundIsRefusedAndWritesNothing() {
        AttemptKey key = keyFor(GameMode.CHALLENGE);
        endRound(challengeRound);

        assertThrows(RoundClosedException.class, () -> adapter.saveIfRevisionMatches(key, 0, played(A)));

        assertEquals(0, count("player_attempts"));
        assertEquals(0, count("attempt_commands"));
    }

    @Test
    void aLaterSaveIntoAnEndedRoundIsRefusedAndWritesNothing() {
        AttemptKey key = keyFor(GameMode.CHALLENGE);
        act(key, GameMode.CHALLENGE, new SubmitAugmentation(newId(), 0, Optional.empty(), A));
        PlayerAttempt loaded = adapter.findByKey(key).orElseThrow();
        perform(loaded, submit(loaded, B));
        List<String> before = rows("player_attempts");
        endRound(challengeRound);

        assertThrows(RoundClosedException.class, () -> adapter.saveIfRevisionMatches(key, 1, loaded));

        assertEquals(before, rows("player_attempts"));
        assertEquals(1, count("attempt_commands"));
        assertEquals(1, count("augmentation_steps"));
    }

    /** The round is being ended: the save waits at the door, then finds it shut and saves nothing. */
    @Test
    void aSaveRacingAnEndingThatCameFirstWaitsThenIsRefused() throws Exception {
        AttemptKey key = keyFor(GameMode.CHALLENGE);

        boolean saved = race(() -> {
            endRound(challengeRound);
            return true;
        }, () -> savedOrRefused(() -> adapter.saveIfRevisionMatches(key, 0, played(A))));

        assertFalse(saved);
        assertEquals(0, count("player_attempts"));
    }

    /** A save is inside the door: the ending waits for it to commit, then sees the saved attempt. */
    @Test
    void anEndingWaitsForASaveAlreadyInside() throws Exception {
        AttemptKey key = keyFor(GameMode.CHALLENGE);

        boolean endingSawTheSave = race(() -> adapter.saveIfRevisionMatches(key, 0, played(A)),
                () -> Boolean.TRUE.equals(new TransactionTemplate(transactionManager).execute(status -> {
                    endRound(challengeRound);
                    return count("player_attempts") == 1;
                })));

        assertTrue(endingSawTheSave);
        assertEquals("ENDED", jdbc.queryForObject("SELECT state FROM session_rounds WHERE id = ?", String.class,
                challengeRound));
    }

    /** Two players' saves in one round go through the door together. */
    @Test
    void savesOfTwoPlayersInOneRoundDoNotWaitForEachOther() throws Exception {
        var holding = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> alexSave = threads.submit(() -> new TransactionTemplate(transactionManager).execute(
                    status -> {
                        boolean saved = adapter.saveIfRevisionMatches(new AttemptKey(challengeRound, alex), 0,
                                played(A));
                        holding.countDown();
                        awaitQuietly(release);
                        return saved;
                    }));
            assertTrue(holding.await(10, TimeUnit.SECONDS));

            Future<Boolean> samSave = threads.submit(
                    () -> adapter.saveIfRevisionMatches(new AttemptKey(challengeRound, sam), 0, played(C)));

            assertTrue(samSave.get(10, TimeUnit.SECONDS), "Sam's save must not wait for Alex's");
            release.countDown();
            assertTrue(alexSave.get(10, TimeUnit.SECONDS));
            assertEquals(2, count("player_attempts"));
        } finally {
            release.countDown();
            threads.shutdownNow();
        }
    }

    /**
     * Ends the round the way LS-4f will: lock its row, then mark it ended by
     * the host. Run alone it commits at once; inside a transaction it holds
     * the row until that commits.
     */
    private void endRound(long roundId) {
        jdbc.queryForObject("SELECT id FROM session_rounds WHERE id = ? FOR NO KEY UPDATE", Long.class, roundId);
        jdbc.update("""
                UPDATE session_rounds SET state = 'ENDED', ended_at = '2026-12-07T10:03:00Z', end_reason = 'HOST'
                WHERE id = ?
                """, roundId);
    }

    /** True when the save went in, false when the round door refused it. */
    private static boolean savedOrRefused(java.util.function.BooleanSupplier save) {
        try {
            return save.getAsBoolean();
        } catch (RoundClosedException refused) {
            return false;
        }
    }

    /** The other request's answer, after its transaction has committed. */
    private static boolean waitFor(Future<Boolean> save) {
        try {
            return save.get(10, TimeUnit.SECONDS);
        } catch (Exception failed) {
            throw new IllegalStateException("The other save did not finish", failed);
        }
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    /** A new Challenge attempt after one move, not yet saved. */
    private static PlayerAttempt played(AugmentationMove move) {
        PlayerAttempt attempt = PlayerAttempt.start(network(), GameMode.CHALLENGE);
        perform(attempt, submit(attempt, move));
        return attempt;
    }

    private static SubmitAugmentation submit(PlayerAttempt attempt, AugmentationMove move) {
        return new SubmitAugmentation(newId(), attempt.revision(), attempt.head(), move);
    }

    private static SubmitFinalAnswer answer(PlayerAttempt twin, FinalAnswer answer) {
        var command = new SubmitFinalAnswer(newId(), twin.revision(), twin.head(), answer);
        perform(twin, command);
        return command;
    }

    private List<String> lastVerdict() {
        return jdbc.queryForObject("""
                SELECT final_status, coalesce(failed_part, 'none') FROM attempt_commands
                WHERE command_type = 'SUBMIT_FINAL_ANSWER' ORDER BY resulting_revision DESC LIMIT 1
                """, (row, i) -> List.of(row.getString(1), row.getString(2)));
    }

    private Map<String, Object> attemptCounters() {
        return jdbc.queryForMap("SELECT status, incorrect_final_submissions FROM player_attempts");
    }

    /** Every row of the table as text, every column included, in insert order. */
    private List<String> rows(String table) {
        return jdbc.queryForList("SELECT t::text FROM " + table + " t ORDER BY id", String.class);
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    /** Alex in the Challenge game's first round, or Kim in the Guided game's round. */
    private AttemptKey keyFor(GameMode mode) {
        return mode == GameMode.CHALLENGE ? new AttemptKey(challengeRound, alex) : new AttemptKey(guidedRound, kim);
    }

    /** Penalties only exist in Challenge Mode (V2's game_sessions_penalties). */
    private long game(String joinCode, GameMode mode) {
        return jdbc.queryForObject("""
                INSERT INTO game_sessions (host_user_id, join_code, title, difficulty, mode, penalties_enabled,
                                           spectating_enabled, state, launched_at)
                VALUES (42, ?, 'Friday race', 'EASY', ?, ?, false, 'IN_ROUND', '2026-12-07T09:00:00Z')
                RETURNING id
                """, Long.class, joinCode, mode.name(), mode == GameMode.CHALLENGE);
    }

    /** An open 5-minute round; V5 requires its three start times. */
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
}
