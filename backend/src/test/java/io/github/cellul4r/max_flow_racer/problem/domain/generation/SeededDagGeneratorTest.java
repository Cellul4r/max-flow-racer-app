package io.github.cellul4r.max_flow_racer.problem.domain.generation;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.GenerationSettings;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.Edge;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SeededDagGeneratorTest {

    private final SeededDagGenerator generator = new SeededDagGenerator();

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void candidatesMeetStructuralPolicyAcrossSeeds(Difficulty difficulty) {
        GenerationSettings settings = difficulty.settings();
        Set<FlowNetwork> variation = new HashSet<>();
        for (long seed = 0; seed < 64; seed++) {
            FlowNetwork graph = generator.create(difficulty, seed);
            variation.add(graph);
            assertEquals(settings.nodeCount(), graph.nodes().size());
            assertEquals(settings.edgeCount(), graph.edges().size());
            assertEquals(new NodeId(1), graph.source());
            assertEquals(new NodeId(settings.nodeCount()), graph.sink());
            for (int i = 0; i < graph.nodes().size(); i++) {
                assertEquals(new NodeId(i + 1L), graph.nodes().get(i));
            }
            for (int i = 0; i < graph.edges().size(); i++) {
                Edge edge = graph.edges().get(i);
                assertEquals(new EdgeId(i + 1L), edge.id());
                assertTrue(edge.from().value() < edge.to().value());
                assertTrue(edge.capacity() >= settings.minCapacity());
                assertTrue(edge.capacity() <= settings.maxCapacity());
                assertTrue(!(edge.from().equals(graph.source()) && edge.to().equals(graph.sink())));
            }
            for (long from = 1; from < settings.nodeCount(); from++) {
                NodeId a = new NodeId(from);
                NodeId b = new NodeId(from + 1);
                assertTrue(graph.edges().stream().anyMatch(edge -> edge.from().equals(a) && edge.to().equals(b)));
            }
        }
        assertTrue(variation.size() > 1);
    }

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void generationIsRepeatableAndStatelessForExtremeSeeds(Difficulty difficulty) {
        for (long seed : new long[]{0, -1, Long.MIN_VALUE, Long.MAX_VALUE}) {
            FlowNetwork original = generator.create(difficulty, seed);
            generator.create(difficulty, 42);
            assertEquals(original, generator.create(difficulty, seed));
        }
    }

    @Test
    void hardMotifSharesOnePositiveCapacity() {
        FlowNetwork graph = generator.create(Difficulty.HARD, 42);
        Set<String> motif = Set.of("1:2", "1:3", "2:3", "2:9", "3:9");
        var capacities = graph.edges().stream()
                .filter(edge -> motif.contains(edge.from().value() + ":" + edge.to().value()))
                .map(Edge::capacity).toList();
        assertEquals(5, capacities.size());
        assertEquals(1, new HashSet<>(capacities).size());
    }

    @Test
    void rejectsNullDifficulty() {
        assertThrows(IllegalArgumentException.class, () -> generator.create(null, 1));
    }
}
