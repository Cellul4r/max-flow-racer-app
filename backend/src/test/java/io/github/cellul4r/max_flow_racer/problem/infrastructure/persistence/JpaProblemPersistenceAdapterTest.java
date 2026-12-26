package io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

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

import io.github.cellul4r.max_flow_racer.problem.domain.SavedProblem;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GeneratedProblem;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GenerationProvenance;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.ReferenceAnalysis;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.ReferenceAugmentation;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.Edge;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualDirection;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;
import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.repository.GraphProblemJpaRepository;
import io.github.cellul4r.max_flow_racer.support.TestAccounts;

/**
 * Integration test against PostgreSQL. The class is not transactional, so the
 * adapter's own read-only transaction is the only one open while it reads the
 * lazy node and edge lists, as in production.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(JpaProblemPersistenceAdapter.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaProblemPersistenceAdapterTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final long OWNER = 7;
    private static final long OTHER_OWNER = 8;
    private static final long MISSING_ID = Long.MAX_VALUE;

    private static final NodeId SOURCE = new NodeId(10);
    private static final NodeId SINK = new NodeId(20);
    private static final NodeId INNER = new NodeId(30);
    private static final EdgeId SOURCE_TO_INNER = new EdgeId(5);
    private static final EdgeId INNER_TO_SINK = new EdgeId(2);
    private static final EdgeId SOURCE_TO_SINK = new EdgeId(9);

    @Autowired
    private JpaProblemPersistenceAdapter adapter;

    @Autowired
    private GraphProblemJpaRepository problems;

    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void deleteAllRows() {
        jdbc.execute("""
                TRUNCATE round_configurations, game_configurations, graph_edges, graph_nodes, graph_problems
                RESTART IDENTITY CASCADE
                """);
    }

    @BeforeEach
    void theOwnersHaveAccounts() {
        TestAccounts.withIds(jdbc, OWNER, OTHER_OWNER);
    }

    @Test
    void loadsTheOwnersProblemWithItsGraphInStoredOrder() {
        GeneratedProblem original = handBuiltProblem();
        long id = save(OWNER, original);

        SavedProblem loaded = adapter.findByIdAndOwnerId(id, OWNER).orElseThrow();

        OffsetDateTime storedCreatedAt = jdbc.queryForObject(
                "SELECT created_at FROM graph_problems WHERE id = ?", OffsetDateTime.class, id);
        assertAll(
                () -> assertEquals(id, loaded.id()),
                () -> assertEquals(Difficulty.EASY, loaded.difficulty()),
                () -> assertEquals(1234L, loaded.requestedSeed()),
                () -> assertEquals("dag-v1", loaded.generatorVersion()),
                () -> assertEquals(storedCreatedAt.toInstant(), loaded.createdAt()),
                () -> assertEquals(original.graph(), loaded.graph()));
    }

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void roundTripsGeneratedProblemsExactly(Difficulty difficulty) {
        GeneratedProblem generated = new GraphGenerator().generate(difficulty, Long.MIN_VALUE);
        long id = save(OWNER, generated);

        SavedProblem loaded = adapter.findByIdAndOwnerId(id, OWNER).orElseThrow();

        assertAll(
                () -> assertEquals(difficulty, loaded.difficulty()),
                () -> assertEquals(Long.MIN_VALUE, loaded.requestedSeed()),
                () -> assertEquals(GraphGenerator.VERSION, loaded.generatorVersion()),
                () -> assertEquals(generated.graph(), loaded.graph()));
    }

    @Test
    void returnsEmptyForAnotherOwnersOrAMissingProblem() {
        long id = save(OWNER, handBuiltProblem());

        assertEquals(Optional.empty(), adapter.findByIdAndOwnerId(id, OTHER_OWNER));
        assertEquals(Optional.empty(), adapter.findByIdAndOwnerId(MISSING_ID, OWNER));
        assertTrue(adapter.findByIdAndOwnerId(id, OWNER).isPresent());
    }

    /** Players solve a round's problem without owning it, so the graph lookup has no owner check. */
    @Test
    void findsAnyProblemsGraphWhoeverOwnsIt() {
        GeneratedProblem original = handBuiltProblem();
        long id = save(OTHER_OWNER, original);

        assertEquals(Optional.of(original.graph()), adapter.findGraph(id));
    }

    @Test
    void findsNoGraphForAMissingProblem() {
        save(OWNER, handBuiltProblem());

        assertEquals(Optional.empty(), adapter.findGraph(MISSING_ID));
    }

    /** The schema allows at most one source, not exactly one, so a bad row must not load as a wrong graph. */
    @Test
    void failsLoudlyWhenAStoredProblemHasNoSource() {
        long id = jdbc.queryForObject("""
                INSERT INTO graph_problems (owner_user_id, difficulty, generation_seed, generator_version,
                        reference_max_flow)
                VALUES (?, 'EASY', 1, 'dag-v1', 1) RETURNING id
                """, Long.class, OWNER);
        jdbc.update("INSERT INTO graph_nodes (problem_id, node_key, node_order, role) VALUES (?, 1, 1, 'INTERNAL')", id);
        jdbc.update("INSERT INTO graph_nodes (problem_id, node_key, node_order, role) VALUES (?, 2, 2, 'SINK')", id);

        var failure = assertThrows(IllegalStateException.class, () -> adapter.findByIdAndOwnerId(id, OWNER));
        assertEquals("Stored problem " + id + " has no SOURCE node", failure.getMessage());
    }

    private long save(long ownerId, GeneratedProblem problem) {
        return problems.saveAndFlush(GraphProblemEntityMapper.toEntity(ownerId, problem)).getId();
    }

    /**
     * Node keys differ from list positions, and the source is not first, so
     * order, key, and role mapping mistakes are distinguishable. The requested
     * and accepted candidate seeds also differ.
     */
    private static GeneratedProblem handBuiltProblem() {
        FlowNetwork graph = new FlowNetwork(
                List.of(INNER, SOURCE, SINK),
                List.of(
                        new Edge(SOURCE_TO_INNER, SOURCE, INNER, 4),
                        new Edge(INNER_TO_SINK, INNER, SINK, 3),
                        new Edge(SOURCE_TO_SINK, SOURCE, SINK, 2)),
                SOURCE,
                SINK);
        ReferenceAnalysis analysis = new ReferenceAnalysis(5, List.of(
                new ReferenceAugmentation(List.of(new ResidualEdgeId(SOURCE_TO_SINK, ResidualDirection.FORWARD)), 2),
                new ReferenceAugmentation(List.of(
                        new ResidualEdgeId(SOURCE_TO_INNER, ResidualDirection.FORWARD),
                        new ResidualEdgeId(INNER_TO_SINK, ResidualDirection.FORWARD)), 3)));
        GenerationProvenance provenance = new GenerationProvenance(
                1234L, OptionalLong.of(5678L), "dag-v1", 2, Optional.empty());
        return new GeneratedProblem(graph, Difficulty.EASY, Difficulty.EASY.settings(), provenance, analysis,
                Optional.empty());
    }
}
