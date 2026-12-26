package io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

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
import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.entity.GraphProblemEntity;
import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.repository.GraphProblemJpaRepository;
import io.github.cellul4r.max_flow_racer.support.TestAccounts;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class GraphProblemPersistenceTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18.6");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final NodeId SOURCE = new NodeId(10);
    private static final NodeId SINK = new NodeId(20);
    private static final NodeId INNER = new NodeId(30);
    private static final EdgeId SOURCE_TO_INNER = new EdgeId(5);
    private static final EdgeId INNER_TO_SINK = new EdgeId(2);
    private static final EdgeId SOURCE_TO_SINK = new EdgeId(9);

    @Autowired
    private GraphProblemJpaRepository problems;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void theOwnersHaveAccounts() {
        TestAccounts.withIds(jdbc, 42, 7);
    }

    @Test
    void storesOwnerDifficultyRequestedSeedVersionAndReferenceMaxFlow() {
        GraphProblemEntity saved = problems.saveAndFlush(GraphProblemEntityMapper.toEntity(42, handBuiltProblem()));

        Map<String, Object> row = jdbc.queryForMap("""
                SELECT owner_user_id, difficulty, generation_seed, generator_version, reference_max_flow, created_at
                FROM graph_problems WHERE id = ?
                """, saved.getId());

        assertTrue(saved.getId() > 0);
        assertEquals(42L, row.get("owner_user_id"));
        assertEquals("EASY", row.get("difficulty"));
        assertEquals(1234L, row.get("generation_seed"));
        assertEquals("dag-v1", row.get("generator_version"));
        assertEquals(5L, row.get("reference_max_flow"));
        assertTrue(row.get("created_at") != null);
    }

    @Test
    void storesNodesInGraphListOrderWithTerminalRoles() {
        GraphProblemEntity saved = problems.saveAndFlush(GraphProblemEntityMapper.toEntity(42, handBuiltProblem()));

        List<List<Object>> nodes = jdbc.query("""
                SELECT node_key, node_order, role FROM graph_nodes WHERE problem_id = ? ORDER BY node_order
                """, (rs, i) -> List.of(rs.getLong("node_key"), rs.getInt("node_order"), rs.getString("role")),
                saved.getId());

        assertEquals(List.of(
                List.of(30L, 1, "INTERNAL"),
                List.of(10L, 2, "SOURCE"),
                List.of(20L, 3, "SINK")), nodes);
    }

    @Test
    void storesEdgesInGraphListOrderWithEndpointsAndCapacities() {
        GraphProblemEntity saved = problems.saveAndFlush(GraphProblemEntityMapper.toEntity(42, handBuiltProblem()));

        List<List<Object>> edges = jdbc.query("""
                SELECT edge_key, edge_order, from_node_key, to_node_key, capacity
                FROM graph_edges WHERE problem_id = ? ORDER BY edge_order
                """, (rs, i) -> List.of(rs.getLong("edge_key"), rs.getInt("edge_order"),
                rs.getLong("from_node_key"), rs.getLong("to_node_key"), rs.getInt("capacity")),
                saved.getId());

        assertEquals(List.of(
                List.of(5L, 1, 10L, 30L, 4),
                List.of(2L, 2, 30L, 20L, 3),
                List.of(9L, 3, 10L, 20L, 2)), edges);
    }

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void storesEveryNodeAndEdgeOfGeneratedProblems(Difficulty difficulty) {
        GeneratedProblem generated = new GraphGenerator().generate(difficulty, 7L);

        GraphProblemEntity saved = problems.saveAndFlush(GraphProblemEntityMapper.toEntity(7, generated));

        assertEquals(generated.graph().nodes().size(), jdbc.queryForObject(
                "SELECT count(*) FROM graph_nodes WHERE problem_id = ?", Integer.class, saved.getId()));
        assertEquals(generated.graph().edges().size(), jdbc.queryForObject(
                "SELECT count(*) FROM graph_edges WHERE problem_id = ?", Integer.class, saved.getId()));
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
