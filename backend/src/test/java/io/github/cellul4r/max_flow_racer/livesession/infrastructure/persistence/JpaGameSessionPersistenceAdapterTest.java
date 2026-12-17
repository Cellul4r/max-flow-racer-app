package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import static io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.SessionPersistenceFixtures.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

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
import io.github.cellul4r.max_flow_racer.livesession.domain.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.NewGameSession;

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

    @Autowired
    private JpaGameSessionPersistenceAdapter adapter;

    @Autowired
    private GameConfigurationJpaRepository configurations;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void insertThreeProblemsAndAConfiguration() {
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
                TRUNCATE session_rounds, game_sessions, round_configurations, game_configurations,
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
        // Nothing finishes a session until LS-4f, so the test does it directly; V5 requires its end time.
        jdbc.update("UPDATE game_sessions SET state = 'FINISHED', ended_at = launched_at");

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
                created.joinCode(), created.settings(), created.state(), created.launchedAt(), created.schedule())),
                adapter.findByIdAndHostId(created.id(), HOST));
    }

    @Test
    void aFailedSaveLeavesNoRowsBehind() {
        NewGameSession broken = launched(CONFIGURATION, "482915", 1, MISSING_PROBLEM);

        assertThrows(DataIntegrityViolationException.class, () -> adapter.createIfJoinCodeFree(broken));
        assertEquals(0, count("game_sessions"));
        assertEquals(0, count("session_rounds"));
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
