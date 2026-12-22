package io.github.cellul4r.max_flow_racer.problem.domain.generation;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.ReferenceAugmentation;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.Edge;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualDirection;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public final class GenerationTestSupport {
    private GenerationTestSupport() {
    }

    public static FlowNetwork graph(int nodeCount, int[][] connections) {
        List<NodeId> nodes = java.util.stream.LongStream.rangeClosed(1, nodeCount).mapToObj(NodeId::new).toList();
        java.util.ArrayList<Edge> edges = new java.util.ArrayList<>();
        for (int[] connection : connections) {
            edges.add(new Edge(new EdgeId(edges.size() + 1L), nodes.get(connection[0] - 1),
                    nodes.get(connection[1] - 1), connection[2]));
        }
        return new FlowNetwork(nodes, edges, nodes.getFirst(), nodes.getLast());
    }

    /** The graph the hidden generator makes for a seed, for tests outside its package. */
    public static FlowNetwork candidateGraph(Difficulty difficulty, long seed) {
        return new SeededDagGenerator().create(difficulty, seed);
    }

    // Independent exhaustive cut oracle; no production residual/path code is used.
    public static long minimumCut(FlowNetwork graph) {
        List<NodeId> inner = graph.nodes().stream()
                .filter(node -> !node.equals(graph.source()) && !node.equals(graph.sink())).toList();
        if (inner.size() > 20) {
            throw new IllegalArgumentException("Test oracle supports at most twenty internal nodes");
        }
        long minimum = Long.MAX_VALUE;
        for (int mask = 0; mask < (1 << inner.size()); mask++) {
            Set<NodeId> side = new HashSet<>();
            side.add(graph.source());
            for (int i = 0; i < inner.size(); i++) {
                if ((mask & (1 << i)) != 0) {
                    side.add(inner.get(i));
                }
            }
            long capacity = 0;
            for (Edge edge : graph.edges()) {
                if (side.contains(edge.from()) && !side.contains(edge.to())) {
                    capacity += edge.capacity();
                }
            }
            minimum = Math.min(minimum, capacity);
        }
        return minimum;
    }

    public static Replay replay(FlowNetwork graph, List<ReferenceAugmentation> trace) {
        Map<EdgeId, Edge> edges = new HashMap<>();
        Map<EdgeId, Long> flows = new HashMap<>();
        for (Edge edge : graph.edges()) {
            edges.put(edge.id(), edge);
            flows.put(edge.id(), 0L);
        }
        long total = 0;
        for (ReferenceAugmentation step : trace) {
            Set<NodeId> visited = new HashSet<>();
            NodeId current = graph.source();
            visited.add(current);
            long bottleneck = Long.MAX_VALUE;
            for (ResidualEdgeId id : step.path()) {
                Edge edge = edges.get(id.edgeId());
                assertTrue(edge != null, "Unknown original edge in trace");
                boolean forward = id.direction() == ResidualDirection.FORWARD;
                assertEquals(current, forward ? edge.from() : edge.to());
                current = forward ? edge.to() : edge.from();
                assertTrue(visited.add(current), "Path revisits a node");
                long available = forward ? edge.capacity() - flows.get(id.edgeId()) : flows.get(id.edgeId());
                assertTrue(available > 0);
                bottleneck = Math.min(bottleneck, available);
            }
            assertEquals(graph.sink(), current);
            assertEquals(bottleneck, step.bottleneck());
            for (ResidualEdgeId id : step.path()) {
                long delta = id.direction() == ResidualDirection.FORWARD ? step.bottleneck() : -step.bottleneck();
                flows.put(id.edgeId(), flows.get(id.edgeId()) + delta);
            }
            total += step.bottleneck();
            for (NodeId node : graph.nodes()) {
                long balance = 0;
                for (Edge edge : graph.edges()) {
                    long value = flows.get(edge.id());
                    assertTrue(value >= 0 && value <= edge.capacity());
                    if (edge.from().equals(node)) balance += value;
                    if (edge.to().equals(node)) balance -= value;
                }
                assertEquals(node.equals(graph.source()) ? total : node.equals(graph.sink()) ? -total : 0, balance);
            }
        }
        return new Replay(total, Map.copyOf(flows));
    }

    public static ResidualEdgeId forward(long id) {
        return new ResidualEdgeId(new EdgeId(id), ResidualDirection.FORWARD);
    }

    public record Replay(long flow, Map<EdgeId, Long> flows) {
    }
}
