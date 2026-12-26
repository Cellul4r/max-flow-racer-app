package io.github.cellul4r.max_flow_racer.problem.domain.generation.reference;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.Edge;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualDirection;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static io.github.cellul4r.max_flow_racer.problem.domain.generation.GenerationTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class ReferenceFlowAnalyzerTest {
    private final ReferenceFlowAnalyzer analyzer = new ReferenceFlowAnalyzer();

    @Test
    void findsKnownFlowWithDeterministicBackwardAugmentation() {
        FlowNetwork graph = graph(6, new int[][]{
                {1,2,1}, {1,3,1}, {2,4,1}, {2,5,1}, {3,4,1}, {4,6,1}, {5,6,1}});
        ReferenceAnalysis result = analyzer.analyze(graph);
        assertEquals(2, result.maxFlow());
        assertEquals(2, result.augmentationCount());
        assertTrue(result.usesBackwardEdges());
        assertEquals(List.of(forward(1), forward(3), forward(6)), result.augmentations().getFirst().path());
        assertEquals(List.of(forward(2), forward(5),
                new ResidualEdgeId(new EdgeId(3), ResidualDirection.BACKWARD), forward(4), forward(7)),
                result.augmentations().getLast().path());
        assertEquals(result.maxFlow(), replay(graph, result.augmentations()).flow());
        assertEquals(minimumCut(graph), result.maxFlow());
        assertEquals(result, analyzer.analyze(graph));
    }

    @Test
    void supportsDisconnectedGraphsAndOppositeOriginalEdges() {
        FlowNetwork disconnected = graph(3, new int[][]{{1,2,5}});
        assertEquals(new ReferenceAnalysis(0, List.of()), analyzer.analyze(disconnected));
        FlowNetwork cyclic = graph(4, new int[][]{
                {1,2,5}, {2,1,7}, {2,3,4}, {3,2,8}, {3,4,6}, {1,4,2}});
        ReferenceAnalysis result = analyzer.analyze(cyclic);
        assertEquals(6, result.maxFlow());
        assertEquals(minimumCut(cyclic), result.maxFlow());
        assertEquals(6, replay(cyclic, result.augmentations()).flow());
    }

    @Test
    void treatsLargeIdsAsOpaqueAndAccumulatesFlowInLong() {
        NodeId source = new NodeId(Long.MAX_VALUE);
        NodeId a = new NodeId(9_007_199_254_740_992L);
        NodeId b = new NodeId(9_007_199_254_740_993L);
        NodeId sink = new NodeId(1);
        FlowNetwork graph = new FlowNetwork(List.of(source, a, b, sink), List.of(
                new Edge(new EdgeId(Long.MAX_VALUE), source, a, Integer.MAX_VALUE),
                new Edge(new EdgeId(Long.MAX_VALUE - 1), a, sink, Integer.MAX_VALUE),
                new Edge(new EdgeId(1), source, b, Integer.MAX_VALUE),
                new Edge(new EdgeId(2), b, sink, Integer.MAX_VALUE)), source, sink);
        ReferenceAnalysis result = analyzer.analyze(graph);
        assertEquals(2L * Integer.MAX_VALUE, result.maxFlow());
        assertEquals(minimumCut(graph), result.maxFlow());
        assertEquals(result.maxFlow(), replay(graph, result.augmentations()).flow());
    }

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void matchesIndependentCutOracleAndReplayForCandidateGraphs(Difficulty difficulty) {
        for (long seed = 0; seed < 64; seed++) {
            FlowNetwork graph = candidateGraph(difficulty, seed);
            ReferenceAnalysis result = analyzer.analyze(graph);
            assertEquals(minimumCut(graph), result.maxFlow(), difficulty + " seed " + seed);
            assertEquals(result.maxFlow(), replay(graph, result.augmentations()).flow());
        }
    }

    @Test
    void rejectsNullGraphAndTrace() {
        assertThrows(IllegalArgumentException.class, () -> analyzer.analyze(null));
        assertThrows(IllegalArgumentException.class, () -> analyzer.replay(graph(3, new int[][]{}), null));
        assertThrows(IllegalArgumentException.class,
                () -> analyzer.replay(graph(3, new int[][]{}), Arrays.asList((ReferenceAugmentation) null)));
    }

    @Test
    void traceRecordsValidateAndDefensivelyCopyCollections() {
        List<ResidualEdgeId> path = new ArrayList<>(List.of(forward(1)));
        ReferenceAugmentation step = new ReferenceAugmentation(path, 3);
        path.clear();
        assertEquals(List.of(forward(1)), step.path());
        assertThrows(UnsupportedOperationException.class, () -> step.path().clear());
        List<ReferenceAugmentation> trace = new ArrayList<>(List.of(step));
        ReferenceAnalysis result = new ReferenceAnalysis(3, trace);
        trace.clear();
        assertEquals(1, result.augmentationCount());
        assertFalse(result.usesBackwardEdges());
        assertThrows(UnsupportedOperationException.class, () -> result.augmentations().clear());
        assertThrows(IllegalArgumentException.class, () -> new ReferenceAugmentation(null, 1));
        assertThrows(IllegalArgumentException.class, () -> new ReferenceAugmentation(List.of(), 1));
        assertThrows(IllegalArgumentException.class,
                () -> new ReferenceAugmentation(Arrays.asList((ResidualEdgeId) null), 1));
        assertThrows(IllegalArgumentException.class, () -> new ReferenceAugmentation(List.of(forward(1)), 0));
        assertThrows(IllegalArgumentException.class, () -> new ReferenceAnalysis(-1, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ReferenceAnalysis(0, null));
        assertThrows(IllegalArgumentException.class,
                () -> new ReferenceAnalysis(0, Arrays.asList((ReferenceAugmentation) null)));
        assertThrows(IllegalArgumentException.class, () -> new ReferenceAnalysis(4, List.of(step)));
    }

    @Test
    void replayRejectsMalformedPathsAndPartialOrExhaustedBottlenecksWithoutMutatingState() {
        FlowNetwork graph = graph(3, new int[][]{{1,2,3}, {2,3,3}});
        ResidualState state = new ResidualState(graph);
        assertThrows(IllegalArgumentException.class, () -> state.push(null));
        assertThrows(IllegalArgumentException.class, () -> state.push(List.of()));
        assertThrows(IllegalArgumentException.class, () -> state.push(List.of(forward(99))));
        assertThrows(IllegalArgumentException.class, () -> state.push(List.of(forward(2), forward(1))));
        assertThrows(IllegalArgumentException.class, () -> state.push(List.of(forward(1))));
        assertThrows(IllegalArgumentException.class, () -> state.push(List.of(forward(1),
                new ResidualEdgeId(new EdgeId(1), ResidualDirection.BACKWARD), forward(1), forward(2))));
        assertThrows(IllegalArgumentException.class,
                () -> state.apply(new ReferenceAugmentation(List.of(forward(1), forward(2)), 2)));
        assertEquals(0, state.flow());
        state.push(List.of(forward(1), forward(2)));
        assertThrows(IllegalArgumentException.class, () -> state.push(List.of(forward(1), forward(2))));
        assertEquals(3, state.flow());
    }
}
