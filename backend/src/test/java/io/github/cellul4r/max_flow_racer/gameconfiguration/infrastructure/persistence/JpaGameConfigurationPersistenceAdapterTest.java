package io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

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

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.NewProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.ProblemToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.RetainedProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.RoundToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.support.TestAccounts;

/**
 * Integration test against PostgreSQL. The class is not transactional, so every
 * adapter call runs and commits in its own transaction, as in production.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(JpaGameConfigurationPersistenceAdapter.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaGameConfigurationPersistenceAdapterTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final long OWNER = 42;
    private static final long OTHER_OWNER = 99;
    private static final long MISSING_ID = Long.MAX_VALUE;
    private static final Instant CREATED = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant UPDATED = Instant.parse("2026-01-02T00:00:00Z");
    private static final Instant UPDATED_LATER = Instant.parse("2026-01-03T00:00:00Z");
    private static final GraphGenerator GENERATOR = new GraphGenerator();

    @Autowired
    private JpaGameConfigurationPersistenceAdapter adapter;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @AfterEach
    void deleteAllRows() {
        jdbc.execute("""
                TRUNCATE round_configurations, game_configurations, graph_edges, graph_nodes, graph_problems
                RESTART IDENTITY CASCADE
                """);
    }

    // ---- create ----

    @BeforeEach
    void theOwnersHaveAccounts() {
        TestAccounts.withIds(jdbc, OWNER, OTHER_OWNER);
    }

    @Test
    void createAssignsConfigurationAndProblemIdsAndReturnsTheSavedSnapshot() {
        GameConfiguration created = adapter.create(snapshot(OWNER, "Title", 0, UPDATED,
                round(1, 10, newProblem(11)), round(2, 15, newProblem(12))));

        assertTrue(created.id() > 0);
        assertEquals(OWNER, created.ownerId());
        assertEquals("Title", created.settings().title());
        assertEquals("Described", created.settings().description());
        assertEquals(Difficulty.EASY, created.settings().difficulty());
        assertEquals(GameMode.CHALLENGE, created.settings().mode());
        assertTrue(created.settings().penaltiesEnabled());
        assertFalse(created.settings().spectatingEnabled());
        assertEquals(0, created.revision());
        assertEquals(CREATED, created.createdAt());
        assertEquals(UPDATED, created.updatedAt());
        assertEquals(List.of(1, 2), created.rounds().stream().map(RoundConfiguration::roundNumber).toList());
        assertEquals(List.of(10, 15), created.rounds().stream().map(RoundConfiguration::timeLimitMinutes).toList());
        assertTrue(created.rounds().stream().allMatch(round -> round.configurationId() == created.id()));
        long firstProblem = problemId(created, 1);
        long secondProblem = problemId(created, 2);
        assertTrue(firstProblem > 0 && secondProblem > 0);
        assertNotEquals(firstProblem, secondProblem);
    }

    @Test
    void createStoresRoundsLinkedToNewProblemsOwnedByTheConfigurationOwner() {
        GameConfiguration created = adapter.create(snapshot(OWNER, "Title", 0, UPDATED,
                round(1, 10, newProblem(11)), round(2, 15, newProblem(12))));

        assertEquals(List.of(
                List.of(1, problemId(created, 1), 10),
                List.of(2, problemId(created, 2), 15)), roundRows(created.id()));
        assertEquals(List.of(List.of(OWNER, 11L), List.of(OWNER, 12L)), jdbc.query("""
                SELECT owner_user_id, generation_seed FROM graph_problems ORDER BY id
                """, (rs, i) -> List.of(rs.getLong("owner_user_id"), rs.getLong("generation_seed"))));
    }

    @Test
    void createRejectsRetainedProblemsWithoutWritingAnyRows() {
        assertThrows(IllegalArgumentException.class, () -> adapter.create(snapshot(OWNER, "Title", 0, UPDATED,
                round(1, 10, newProblem(11)), round(2, 15, new RetainedProblem(1)))));

        assertEquals(0, count("game_configurations"));
        assertEquals(0, count("graph_problems"));
    }

    @Test
    void createRollsBackItsNewProblemsWhenTheConfigurationInsertFails() {
        // GameSettings now rejects a blank title before persistence, so the database's
        // timestamp check provides the late failure that must roll back the new problems.
        assertThrows(DataIntegrityViolationException.class, () -> adapter.create(snapshot(OWNER, "Title", 0,
                CREATED.minusSeconds(1), round(1, 10, newProblem(11)))));

        assertEquals(0, count("game_configurations"));
        assertEquals(0, count("graph_problems"));
    }

    // ---- read ----

    @Test
    void findByIdAndOwnerIdReturnsTheSnapshotThatCreateReturned() {
        GameConfiguration created = adapter.create(snapshot(OWNER, "Title", 0, UPDATED,
                round(1, 10, newProblem(11)), round(2, 15, newProblem(12)), round(3, 20, newProblem(13))));

        assertEquals(Optional.of(created), adapter.findByIdAndOwnerId(created.id(), OWNER));
    }

    @Test
    void findByIdAndOwnerIdIsEmptyForAnotherOwnerAndForMissingIds() {
        GameConfiguration created = adapter.create(snapshot(OWNER, "Title", 0, UPDATED,
                round(1, 10, newProblem(11))));

        assertEquals(Optional.empty(), adapter.findByIdAndOwnerId(created.id(), OTHER_OWNER));
        assertEquals(Optional.empty(), adapter.findByIdAndOwnerId(MISSING_ID, OWNER));
    }

    @Test
    void findAllByOwnerIdReturnsOnlyTheOwnersSnapshotsInCreationOrder() {
        GameConfiguration first = adapter.create(snapshot(OWNER, "First", 0, UPDATED,
                round(1, 10, newProblem(11)), round(2, 15, newProblem(12))));
        adapter.create(snapshot(OTHER_OWNER, "Theirs", 0, UPDATED, round(1, 10, newProblem(13))));
        GameConfiguration second = adapter.create(snapshot(OWNER, "Second", 0, UPDATED,
                round(1, 10, newProblem(14))));

        assertEquals(List.of(first, second), adapter.findAllByOwnerId(OWNER));
    }

    // ---- update ----

    @Test
    void updateReplacesTheSnapshotKeepingRetainedProblemsAndInsertingNewOnes() {
        GameConfiguration created = adapter.create(snapshot(OWNER, "Title", 0, UPDATED,
                round(1, 10, newProblem(11)), round(2, 15, newProblem(12))));
        long retained = problemId(created, 1);
        long replaced = problemId(created, 2);

        GameConfiguration updated = adapter.updateIfRevisionMatches(created.id(), 0, new ConfigurationToSave(
                OWNER, new GameSettings("Updated", "Now described", Difficulty.EASY, GameMode.GUIDED, false, true),
                1, CREATED, UPDATED_LATER, new RoundSchedule<>(List.of(
                        round(1, 25, new RetainedProblem(retained)),
                        round(2, 15, newProblem(21)),
                        round(3, 20, newProblem(22)))))).orElseThrow();

        assertEquals(created.id(), updated.id());
        assertEquals("Updated", updated.settings().title());
        assertEquals("Now described", updated.settings().description());
        assertEquals(GameMode.GUIDED, updated.settings().mode());
        assertFalse(updated.settings().penaltiesEnabled());
        assertTrue(updated.settings().spectatingEnabled());
        assertEquals(1, updated.revision());
        assertEquals(CREATED, updated.createdAt());
        assertEquals(UPDATED_LATER, updated.updatedAt());
        assertEquals(retained, problemId(updated, 1));
        assertEquals(25, updated.rounds().getFirst().timeLimitMinutes());
        long newSecond = problemId(updated, 2);
        long newThird = problemId(updated, 3);
        assertTrue(newSecond > 0 && newThird > 0);
        assertEquals(4, List.of(retained, replaced, newSecond, newThird).stream().distinct().count());
        assertEquals(Optional.of(updated), adapter.findByIdAndOwnerId(created.id(), OWNER));
        assertEquals(CREATED, jdbc.queryForObject(
                "SELECT created_at FROM game_configurations WHERE id = ?", Instant.class, created.id()));
    }

    @Test
    void updateDeletesDroppedRoundsButKeepsTheirProblems() {
        GameConfiguration created = adapter.create(snapshot(OWNER, "Title", 0, UPDATED,
                round(1, 10, newProblem(11)), round(2, 15, newProblem(12)), round(3, 20, newProblem(13))));
        long kept = problemId(created, 1);

        adapter.updateIfRevisionMatches(created.id(), 0, snapshot(OWNER, "Title", 1, UPDATED_LATER,
                round(1, 10, new RetainedProblem(kept)))).orElseThrow();

        assertEquals(List.of(List.of(1, kept, 10)), roundRows(created.id()));
        assertEquals(3, count("graph_problems"));
    }

    @Test
    void updateWithAStaleRevisionReturnsEmptyAndWritesNothing() {
        GameConfiguration created = adapter.create(snapshot(OWNER, "Title", 0, UPDATED,
                round(1, 10, newProblem(11))));

        Optional<GameConfiguration> result = adapter.updateIfRevisionMatches(created.id(), 5,
                snapshot(OWNER, "Stale", 6, UPDATED_LATER, round(1, 10, newProblem(21))));

        assertEquals(Optional.empty(), result);
        assertEquals(Optional.of(created), adapter.findByIdAndOwnerId(created.id(), OWNER));
        assertEquals(1, count("graph_problems"));
    }

    @Test
    void updateForAnotherOwnerOrMissingIdReturnsEmptyAndWritesNothing() {
        GameConfiguration created = adapter.create(snapshot(OWNER, "Title", 0, UPDATED,
                round(1, 10, newProblem(11))));

        assertEquals(Optional.empty(), adapter.updateIfRevisionMatches(created.id(), 0,
                snapshot(OTHER_OWNER, "Hijacked", 1, UPDATED_LATER, round(1, 10, newProblem(21)))));
        assertEquals(Optional.empty(), adapter.updateIfRevisionMatches(MISSING_ID, 0,
                snapshot(OWNER, "Missing", 1, UPDATED_LATER, round(1, 10, newProblem(22)))));

        assertEquals(Optional.of(created), adapter.findByIdAndOwnerId(created.id(), OWNER));
        assertEquals(1, count("graph_problems"));
    }

    @Test
    void updateRollsBackTheRevisionClaimWhenALaterWriteFails() {
        GameConfiguration created = adapter.create(snapshot(OWNER, "Title", 0, UPDATED,
                round(1, 10, newProblem(11))));

        // RoundSchedule now rejects invalid rounds before persistence, so a retained problem
        // that does not exist provides the late foreign-key failure, after the revision claim
        // and after round 2's new problem was inserted.
        assertThrows(DataIntegrityViolationException.class, () -> adapter.updateIfRevisionMatches(created.id(), 0,
                snapshot(OWNER, "Broken", 1, UPDATED_LATER, round(1, 10, problemRetainedFrom(created, 1)),
                        round(2, 10, newProblem(21)), round(3, 10, new RetainedProblem(MISSING_ID)))));

        assertEquals(Optional.of(created), adapter.findByIdAndOwnerId(created.id(), OWNER));
        assertEquals(1, count("graph_problems"));
    }

    @Test
    void concurrentUpdatesWithTheSameExpectedRevisionLetExactlyOneWin() throws Exception {
        GameConfiguration created = adapter.create(snapshot(OWNER, "Title", 0, UPDATED,
                round(1, 10, newProblem(11))));
        RoundToSave keepRound = round(1, 10, problemRetainedFrom(created, 1));
        CountDownLatch firstClaimed = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            Future<Optional<GameConfiguration>> first = threads.submit(() -> new TransactionTemplate(
                    transactionManager).execute(status -> {
                        Optional<GameConfiguration> result = adapter.updateIfRevisionMatches(created.id(), 0,
                                snapshot(OWNER, "First", 1, UPDATED_LATER, keepRound));
                        firstClaimed.countDown();
                        awaitOrFail(releaseFirst);
                        return result;
                    }));
            awaitOrFail(firstClaimed);

            Future<Optional<GameConfiguration>> second = threads.submit(() -> adapter.updateIfRevisionMatches(
                    created.id(), 0, snapshot(OWNER, "Second", 1, UPDATED_LATER, keepRound)));
            awaitBlockedOnRowLock();
            releaseFirst.countDown();

            assertTrue(first.get(10, TimeUnit.SECONDS).isPresent());
            assertEquals(Optional.empty(), second.get(10, TimeUnit.SECONDS));
        } finally {
            releaseFirst.countDown();
            threads.shutdownNow();
        }
        GameConfiguration stored = adapter.findByIdAndOwnerId(created.id(), OWNER).orElseThrow();
        assertEquals("First", stored.settings().title());
        assertEquals(1, stored.revision());
    }

    // ---- delete ----

    @Test
    void deleteRemovesTheConfigurationAndItsRoundsButKeepsItsProblems() {
        GameConfiguration created = adapter.create(snapshot(OWNER, "Title", 0, UPDATED,
                round(1, 10, newProblem(11)), round(2, 15, newProblem(12))));

        assertTrue(adapter.deleteByIdAndOwnerId(created.id(), OWNER));

        assertEquals(0, count("game_configurations"));
        assertEquals(0, count("round_configurations"));
        assertEquals(2, count("graph_problems"));
    }

    @Test
    void deleteForAnotherOwnerOrMissingIdReturnsFalseAndKeepsAllRows() {
        GameConfiguration created = adapter.create(snapshot(OWNER, "Title", 0, UPDATED,
                round(1, 10, newProblem(11)), round(2, 15, newProblem(12))));

        assertFalse(adapter.deleteByIdAndOwnerId(created.id(), OTHER_OWNER));
        assertFalse(adapter.deleteByIdAndOwnerId(MISSING_ID, OWNER));

        assertEquals(Optional.of(created), adapter.findByIdAndOwnerId(created.id(), OWNER));
        assertEquals(2, count("round_configurations"));
    }

    // ---- fixtures and helpers ----

    private static ConfigurationToSave snapshot(long ownerId, String title, long revision, Instant updatedAt,
            RoundToSave... rounds) {
        var settings = new GameSettings(title, "Described", Difficulty.EASY, GameMode.CHALLENGE, true, false);
        return new ConfigurationToSave(ownerId, settings, revision, CREATED, updatedAt,
                new RoundSchedule<>(List.of(rounds)));
    }

    private static RoundToSave round(int roundNumber, int timeLimitMinutes, ProblemToSave problem) {
        return new RoundToSave(roundNumber, timeLimitMinutes, problem);
    }

    private static NewProblem newProblem(long seed) {
        return new NewProblem(GENERATOR.generate(Difficulty.EASY, seed));
    }

    private static RetainedProblem problemRetainedFrom(GameConfiguration configuration, int roundNumber) {
        return new RetainedProblem(problemId(configuration, roundNumber));
    }

    private static long problemId(GameConfiguration configuration, int roundNumber) {
        return configuration.rounds().get(roundNumber - 1).problemId();
    }

    private List<List<Object>> roundRows(long configurationId) {
        return jdbc.query("""
                SELECT round_number, problem_id, time_limit_minutes
                FROM round_configurations WHERE configuration_id = ? ORDER BY round_number
                """, (rs, i) -> List.of(rs.getInt("round_number"), rs.getLong("problem_id"),
                rs.getInt("time_limit_minutes")), configurationId);
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    /** Waits until a PostgreSQL session is blocked waiting for a lock, i.e. the second update's row lock. */
    private void awaitBlockedOnRowLock() throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (System.nanoTime() < deadline) {
            Integer waiting = jdbc.queryForObject("""
                    SELECT count(*) FROM pg_stat_activity
                    WHERE datname = current_database() AND wait_event_type = 'Lock'
                    """, Integer.class);
            if (waiting != null && waiting > 0) {
                return;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("The second update never waited for the row lock");
    }

    private static void awaitOrFail(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError("Timed out waiting for the other update");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted while waiting for the other update", interrupted);
        }
    }
}
