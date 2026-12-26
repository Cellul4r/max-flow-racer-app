package io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence.entity.GameConfigurationEntity;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.GraphProblemEntityMapper;
import io.github.cellul4r.max_flow_racer.support.TestAccounts;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class GameConfigurationJpaRepositoryTest {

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

    @Autowired
    private GameConfigurationJpaRepository configurations;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbc;

    private long problemA;
    private long problemB;
    private long problemC;

    @BeforeEach
    void persistProblemsForRoundForeignKeys() {
        TestAccounts.withIds(jdbc, OWNER, OTHER_OWNER);
        problemA = persistProblem(1);
        problemB = persistProblem(2);
        problemC = persistProblem(3);
    }

    @Test
    void findByIdAndOwnerUserIdReturnsOwnedConfigurationWithRoundsLoaded() {
        long id = persistConfiguration(OWNER, "Mine", 2);

        Optional<GameConfigurationEntity> found = configurations.findByIdAndOwnerUserId(id, OWNER);

        assertTrue(found.isPresent());
        assertEquals("Mine", found.get().getTitle());
        assertTrue(roundsLoaded(found.get()), "rounds must be fetched with the configuration");
        assertEquals(List.of(1, 2), roundNumbers(found.get()));
    }

    @Test
    void findByIdAndOwnerUserIdIsEmptyForAnotherOwnersConfiguration() {
        long id = persistConfiguration(OWNER, "Mine", 1);

        assertEquals(Optional.empty(), configurations.findByIdAndOwnerUserId(id, OTHER_OWNER));
    }

    @Test
    void findByIdAndOwnerUserIdIsEmptyForMissingId() {
        persistConfiguration(OWNER, "Mine", 1);

        assertEquals(Optional.empty(), configurations.findByIdAndOwnerUserId(MISSING_ID, OWNER));
    }

    @Test
    void findAllByOwnerUserIdReturnsOnlyOwnedConfigurationsOnceEachInIdOrderWithRoundsLoaded() {
        long first = persistConfiguration(OWNER, "First", 3);
        persistConfiguration(OTHER_OWNER, "Theirs", 1);
        long second = persistConfiguration(OWNER, "Second", 1);

        List<GameConfigurationEntity> found = configurations.findAllByOwnerUserIdOrderByIdAsc(OWNER);

        assertEquals(List.of(first, second), found.stream().map(GameConfigurationEntity::getId).toList());
        assertEquals(List.of("First", "Second"), found.stream().map(GameConfigurationEntity::getTitle).toList());
        assertTrue(found.stream().allMatch(this::roundsLoaded), "rounds must be fetched with the configurations");
        assertEquals(List.of(1, 2, 3), roundNumbers(found.getFirst()));
    }

    @Test
    void findAllByOwnerUserIdIsEmptyForOwnerWithoutConfigurations() {
        persistConfiguration(OTHER_OWNER, "Theirs", 1);

        assertEquals(List.of(), configurations.findAllByOwnerUserIdOrderByIdAsc(OWNER));
    }

    @Test
    void deleteByIdAndOwnerUserIdRemovesConfigurationAndItsRounds() {
        long id = persistConfiguration(OWNER, "Mine", 2);

        long deleted = configurations.deleteByIdAndOwnerUserId(id, OWNER);
        entityManager.flush();

        assertEquals(1, deleted);
        assertEquals(0, countConfigurations(id));
        assertEquals(0, countRounds(id));
    }

    @Test
    void deleteByIdAndOwnerUserIdLeavesAnotherOwnersConfigurationUntouched() {
        long id = persistConfiguration(OWNER, "Mine", 2);

        long deleted = configurations.deleteByIdAndOwnerUserId(id, OTHER_OWNER);
        entityManager.flush();

        assertEquals(0, deleted);
        assertEquals(1, countConfigurations(id));
        assertEquals(2, countRounds(id));
    }

    @Test
    void compareAndSetRevisionStoresNewRevisionWhenIdOwnerAndRevisionMatch() {
        long id = persistConfiguration(OWNER, "Mine", 1);

        int updated = configurations.compareAndSetRevision(id, OWNER, 0, 1);

        assertEquals(1, updated);
        assertEquals(1L, storedRevision(id));
    }

    @Test
    void compareAndSetRevisionChangesNothingForStaleRevisionOtherOwnerOrMissingId() {
        long id = persistConfiguration(OWNER, "Mine", 1);

        assertEquals(0, configurations.compareAndSetRevision(id, OWNER, 5, 6));
        assertEquals(0, configurations.compareAndSetRevision(id, OTHER_OWNER, 0, 1));
        assertEquals(0, configurations.compareAndSetRevision(MISSING_ID, OWNER, 0, 1));
        assertEquals(0L, storedRevision(id));
    }

    @Test
    void compareAndSetRevisionLetsLaterReadsSeeTheNewRevision() {
        long id = persistConfiguration(OWNER, "Mine", 1);
        assertEquals(0L, configurations.findByIdAndOwnerUserId(id, OWNER).orElseThrow().getRevision());

        configurations.compareAndSetRevision(id, OWNER, 0, 1);

        assertEquals(1L, configurations.findByIdAndOwnerUserId(id, OWNER).orElseThrow().getRevision());
    }

    /**
     * Characterizes an assumption, not repository code: Hibernate's AUTO flush
     * writes pending changes before the bulk update, so clearing the persistence
     * context afterwards does not discard them.
     */
    @Test
    void compareAndSetRevisionKeepsPendingChangesMadeBeforeIt() {
        long id = persistConfiguration(OWNER, "Mine", 1);
        GameConfigurationEntity loaded = configurations.findByIdAndOwnerUserId(id, OWNER).orElseThrow();
        loaded.updateDetails("Pending title", null, Difficulty.EASY, GameMode.GUIDED, false, true, 0, UPDATED);

        configurations.compareAndSetRevision(id, OWNER, 0, 1);

        assertEquals("Pending title", jdbc.queryForObject(
                "SELECT title FROM game_configurations WHERE id = ?", String.class, id));
        assertEquals(1L, storedRevision(id));
    }

    /** Persists with rounds 1..roundCount, flushes, and clears so reads hit the database. */
    private long persistConfiguration(long ownerUserId, String title, int roundCount) {
        GameConfigurationEntity configuration = new GameConfigurationEntity(ownerUserId, title, null,
                Difficulty.EASY, GameMode.GUIDED, false, true, 0, CREATED, UPDATED);
        long[] problems = { problemA, problemB, problemC };
        for (int round = 1; round <= roundCount; round++) {
            configuration.addRound(round, problems[round - 1], 10);
        }
        entityManager.persistAndFlush(configuration);
        entityManager.clear();
        return configuration.getId();
    }

    private long persistProblem(long seed) {
        return entityManager.persist(GraphProblemEntityMapper.toEntity(OWNER,
                new GraphGenerator().generate(Difficulty.EASY, seed))).getId();
    }

    private boolean roundsLoaded(GameConfigurationEntity configuration) {
        return entityManager.getEntityManager().getEntityManagerFactory().getPersistenceUnitUtil()
                .isLoaded(configuration, "rounds");
    }

    private static List<Integer> roundNumbers(GameConfigurationEntity configuration) {
        return configuration.getRounds().stream().map(round -> round.getRoundNumber()).toList();
    }

    private long storedRevision(long id) {
        return jdbc.queryForObject("SELECT revision FROM game_configurations WHERE id = ?", Long.class, id);
    }

    private int countConfigurations(long id) {
        return jdbc.queryForObject("SELECT count(*) FROM game_configurations WHERE id = ?", Integer.class, id);
    }

    private int countRounds(long configurationId) {
        return jdbc.queryForObject("SELECT count(*) FROM round_configurations WHERE configuration_id = ?",
                Integer.class, configurationId);
    }
}
