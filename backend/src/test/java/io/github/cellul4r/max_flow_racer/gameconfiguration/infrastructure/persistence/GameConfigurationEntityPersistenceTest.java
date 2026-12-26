package io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;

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
import io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence.entity.GameConfigurationEntity.RoundValues;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.GraphProblemEntityMapper;
import io.github.cellul4r.max_flow_racer.support.TestAccounts;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class GameConfigurationEntityPersistenceTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final Instant CREATED = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant UPDATED = Instant.parse("2026-01-02T00:00:00Z");
    private static final Instant UPDATED_LATER = Instant.parse("2026-01-03T00:00:00Z");

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbc;

    private long problemA;
    private long problemB;
    private long problemC;
    private long problemD;

    @BeforeEach
    void persistProblemsForRoundForeignKeys() {
        TestAccounts.withIds(jdbc, 42);
        problemA = persistProblem(1);
        problemB = persistProblem(2);
        problemC = persistProblem(3);
        problemD = persistProblem(4);
    }

    @Test
    void persistsConfigurationColumnsAndRoundRows() {
        GameConfigurationEntity configuration = configuration();
        configuration.addRound(1, problemA, 10);
        configuration.addRound(2, problemB, 15);

        entityManager.persistAndFlush(configuration);

        Map<String, Object> row = configurationRow(configuration.getId());
        assertTrue(configuration.getId() > 0);
        assertEquals(42L, row.get("owner_user_id"));
        assertEquals("Title", row.get("title"));
        assertNull(row.get("description"));
        assertEquals("EASY", row.get("difficulty"));
        assertEquals("CHALLENGE", row.get("mode"));
        assertEquals(true, row.get("penalties_enabled"));
        assertEquals(false, row.get("spectating_enabled"));
        assertEquals(0L, row.get("revision"));
        assertEquals(CREATED, ((Timestamp) row.get("created_at")).toInstant());
        assertEquals(UPDATED, ((Timestamp) row.get("updated_at")).toInstant());
        assertEquals(List.of(
                List.of(1, problemA, 10),
                List.of(2, problemB, 15)), roundRows(configuration.getId()));
    }

    @Test
    void gettersReturnStoredValuesWithRoundsOrderedByNumber() {
        GameConfigurationEntity configuration = configuration();
        configuration.addRound(2, problemB, 15);
        configuration.addRound(1, problemA, 10);
        entityManager.persistAndFlush(configuration);
        entityManager.clear();

        GameConfigurationEntity loaded = entityManager.find(GameConfigurationEntity.class, configuration.getId());

        assertEquals(configuration.getId(), loaded.getId());
        assertEquals(42L, loaded.getOwnerUserId());
        assertEquals("Title", loaded.getTitle());
        assertNull(loaded.getDescription());
        assertEquals(Difficulty.EASY, loaded.getDifficulty());
        assertEquals(GameMode.CHALLENGE, loaded.getMode());
        assertTrue(loaded.isPenaltiesEnabled());
        assertEquals(false, loaded.isSpectatingEnabled());
        assertEquals(0L, loaded.getRevision());
        assertEquals(CREATED, loaded.getCreatedAt());
        assertEquals(UPDATED, loaded.getUpdatedAt());
        assertEquals(List.of(
                List.of(1, problemA, 10),
                List.of(2, problemB, 15)), roundValues(loaded));
    }

    @Test
    void replaceRoundsUpdatesKeptRoundsInPlaceAndDeletesDroppedRounds() {
        long id = persistConfigurationWithRounds(
                new RoundValues(1, problemA, 10),
                new RoundValues(2, problemB, 15),
                new RoundValues(3, problemC, 20));
        GameConfigurationEntity loaded = entityManager.find(GameConfigurationEntity.class, id);

        loaded.replaceRounds(List.of(
                new RoundValues(1, problemA, 25),
                new RoundValues(2, problemD, 15)));
        entityManager.flush();

        assertEquals(List.of(
                List.of(1, problemA, 25),
                List.of(2, problemD, 15)), roundRows(id));
    }

    @Test
    void replaceRoundsAddsNewRoundNumbers() {
        long id = persistConfigurationWithRounds(new RoundValues(1, problemA, 10));
        GameConfigurationEntity loaded = entityManager.find(GameConfigurationEntity.class, id);

        loaded.replaceRounds(List.of(
                new RoundValues(1, problemA, 10),
                new RoundValues(2, problemB, 15),
                new RoundValues(3, problemC, 20)));
        entityManager.flush();

        assertEquals(List.of(
                List.of(1, problemA, 10),
                List.of(2, problemB, 15),
                List.of(3, problemC, 20)), roundRows(id));
    }

    @Test
    void updateDetailsChangesScalarColumnsButKeepsOwnerAndCreatedAt() {
        long id = persistConfigurationWithRounds(new RoundValues(1, problemA, 10));
        GameConfigurationEntity loaded = entityManager.find(GameConfigurationEntity.class, id);

        loaded.updateDetails("New title", "Now described", Difficulty.HARD, GameMode.GUIDED, false, true, 1,
                UPDATED_LATER);
        entityManager.flush();

        Map<String, Object> row = configurationRow(id);
        assertEquals(42L, row.get("owner_user_id"));
        assertEquals("New title", row.get("title"));
        assertEquals("Now described", row.get("description"));
        assertEquals("HARD", row.get("difficulty"));
        assertEquals("GUIDED", row.get("mode"));
        assertEquals(false, row.get("penalties_enabled"));
        assertEquals(true, row.get("spectating_enabled"));
        assertEquals(1L, row.get("revision"));
        assertEquals(CREATED, ((Timestamp) row.get("created_at")).toInstant());
        assertEquals(UPDATED_LATER, ((Timestamp) row.get("updated_at")).toInstant());
    }

    @Test
    void replaceRoundsRejectsDuplicateRoundNumbersWithoutChangingRounds() {
        GameConfigurationEntity configuration = configuration();
        configuration.addRound(1, problemA, 10);

        assertThrows(IllegalArgumentException.class, () -> configuration.replaceRounds(List.of(
                new RoundValues(1, problemB, 15),
                new RoundValues(1, problemC, 20))));

        assertEquals(List.of(List.of(1, problemA, 10)), roundValues(configuration));
    }

    private static GameConfigurationEntity configuration() {
        return new GameConfigurationEntity(42, "Title", null, Difficulty.EASY, GameMode.CHALLENGE, true, false, 0,
                CREATED, UPDATED);
    }

    /** Persists, flushes, and clears so the caller works on a freshly loaded entity. */
    private long persistConfigurationWithRounds(RoundValues... rounds) {
        GameConfigurationEntity configuration = configuration();
        for (RoundValues round : rounds) {
            configuration.addRound(round.roundNumber(), round.problemId(), round.timeLimitMinutes());
        }
        entityManager.persistAndFlush(configuration);
        entityManager.clear();
        return configuration.getId();
    }

    private long persistProblem(long seed) {
        return entityManager.persist(GraphProblemEntityMapper.toEntity(42,
                new GraphGenerator().generate(Difficulty.EASY, seed))).getId();
    }

    private Map<String, Object> configurationRow(long id) {
        return jdbc.queryForMap("""
                SELECT owner_user_id, title, description, difficulty, mode, penalties_enabled,
                       spectating_enabled, revision, created_at, updated_at
                FROM game_configurations WHERE id = ?
                """, id);
    }

    private List<List<Object>> roundRows(long configurationId) {
        return jdbc.query("""
                SELECT round_number, problem_id, time_limit_minutes
                FROM round_configurations WHERE configuration_id = ? ORDER BY round_number
                """, (rs, i) -> List.of(rs.getInt("round_number"), rs.getLong("problem_id"),
                rs.getInt("time_limit_minutes")), configurationId);
    }

    private static List<List<Object>> roundValues(GameConfigurationEntity configuration) {
        return configuration.getRounds().stream()
                .map(round -> List.<Object>of(round.getRoundNumber(), round.getProblemId(),
                        round.getTimeLimitMinutes()))
                .toList();
    }
}
