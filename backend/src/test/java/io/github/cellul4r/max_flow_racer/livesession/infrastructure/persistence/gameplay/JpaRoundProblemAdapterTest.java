package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.gameplay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundProblem;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GeneratedProblem;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.GraphProblemEntityMapper;
import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.JpaProblemPersistenceAdapter;
import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.repository.GraphProblemJpaRepository;
import io.github.cellul4r.max_flow_racer.support.TestAccounts;

/**
 * Integration test against PostgreSQL: a round gives the graph its players
 * solve and its game's mode. The class is not transactional, so each lookup
 * runs in its own transaction, as in production. Problems are saved through
 * the problem module's mapper; games and rounds are inserted with SQL.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import({ JpaRoundProblemAdapter.class, JpaProblemPersistenceAdapter.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaRoundProblemAdapterTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final long HOST = 42;
    private static final long PROBLEM_OWNER = 7;

    @Autowired
    private JpaRoundProblemAdapter adapter;

    @Autowired
    private GraphProblemJpaRepository problems;

    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void deleteAllRows() {
        jdbc.execute("""
                TRUNCATE session_rounds, game_sessions, graph_edges, graph_nodes, graph_problems
                RESTART IDENTITY CASCADE
                """);
    }

    @BeforeEach
    void theOwnersHaveAccounts() {
        TestAccounts.withIds(jdbc, HOST, PROBLEM_OWNER);
    }

    @ParameterizedTest
    @EnumSource(GameMode.class)
    void aRoundGivesItsProblemsGraphAndItsGamesMode(GameMode mode) {
        FlowNetwork graph = graph(1);
        long round = round(game("482915", mode), 1, problem(1));

        assertEquals(Optional.of(new RoundProblem(graph, mode)), adapter.find(round));
    }

    /** The host launched the game with problems someone else created; players own neither. */
    @Test
    void findsTheProblemWhoeverOwnsIt() {
        FlowNetwork graph = graph(1);
        long problem = problem(1);
        assertNotEquals(HOST, jdbc.queryForObject("SELECT owner_user_id FROM graph_problems WHERE id = ?",
                Long.class, problem));

        long round = round(game("482915", GameMode.GUIDED), 1, problem);

        assertEquals(graph, adapter.find(round).orElseThrow().network());
    }

    /** Problems are saved in reverse, so a round's ID never equals its problem's ID by chance. */
    @Test
    void eachRoundOfAGameGivesItsOwnProblem() {
        FlowNetwork first = graph(1);
        FlowNetwork second = graph(2);
        assertNotEquals(first, second);
        long secondProblem = problem(2);
        long firstProblem = problem(1);
        long game = game("482915", GameMode.CHALLENGE);
        long roundOne = round(game, 1, firstProblem);
        long roundTwo = round(game, 2, secondProblem);
        assertNotEquals(roundOne, firstProblem);

        assertEquals(first, adapter.find(roundOne).orElseThrow().network());
        assertEquals(second, adapter.find(roundTwo).orElseThrow().network());
    }

    @Test
    void anUnknownRoundGivesNothing() {
        long round = round(game("482915", GameMode.GUIDED), 1, problem(1));

        assertEquals(Optional.empty(), adapter.find(round + 1));
    }

    /** The generator gives the same graph for the same seed, so {@code graph(n)} is what {@code problem(n)} saved. */
    private static FlowNetwork graph(long seed) {
        return generated(seed).graph();
    }

    private long problem(long seed) {
        return problems.saveAndFlush(GraphProblemEntityMapper.toEntity(PROBLEM_OWNER, generated(seed))).getId();
    }

    private static GeneratedProblem generated(long seed) {
        return new GraphGenerator().generate(Difficulty.EASY, seed);
    }

    /** Penalties only exist in Challenge Mode (V2's game_sessions_penalties). */
    private long game(String joinCode, GameMode mode) {
        return jdbc.queryForObject("""
                INSERT INTO game_sessions (host_user_id, join_code, title, difficulty, mode, penalties_enabled,
                                           spectating_enabled, state, launched_at)
                VALUES (?, ?, 'Friday race', 'EASY', ?, ?, false, 'LOBBY', '2026-12-07T09:00:00Z')
                RETURNING id
                """, Long.class, HOST, joinCode, mode.name(), mode == GameMode.CHALLENGE);
    }

    private long round(long game, int number, long problem) {
        return jdbc.queryForObject("""
                INSERT INTO session_rounds (session_id, round_number, problem_id, time_limit_minutes, state)
                VALUES (?, ?, ?, 5, 'PENDING') RETURNING id
                """, Long.class, game, number, problem);
    }
}
