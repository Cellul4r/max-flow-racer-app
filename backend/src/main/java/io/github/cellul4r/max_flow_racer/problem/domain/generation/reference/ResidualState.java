package io.github.cellul4r.max_flow_racer.problem.domain.generation.reference;

import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualDirection;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdge;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualNetworkFactory;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Mutable working state confined to a single computation. IDs are never array indexes. */
final class ResidualState {
    private final FlowNetwork graph;
    private final Map<NodeId, List<ResidualEdge>> outgoing = new LinkedHashMap<>();
    private final Map<ResidualEdgeId, ResidualEdge> edges = new HashMap<>();
    private final Map<ResidualEdgeId, Integer> capacities = new HashMap<>();
    private long flow;

    ResidualState(FlowNetwork graph) {
        if (graph == null) {
            throw new IllegalArgumentException("Flow network must not be null");
        }
        this.graph = graph;
        for (NodeId node : graph.nodes()) {
            outgoing.put(node, new ArrayList<>());
        }
        for (ResidualEdge edge : new ResidualNetworkFactory().createInitialEdges(graph)) {
            outgoing.get(edge.from()).add(edge);
            edges.put(edge.id(), edge);
            capacities.put(edge.id(), edge.capacity());
        }
    }

    long flow() {
        return flow;
    }

    Optional<ReferenceAugmentation> next(boolean forwardOnly) {
        ArrayDeque<NodeId> queue = new ArrayDeque<>();
        Map<NodeId, ResidualEdge> parent = new HashMap<>();
        Set<NodeId> visited = new HashSet<>();
        visited.add(graph.source());
        queue.add(graph.source());
        while (!queue.isEmpty() && !visited.contains(graph.sink())) {
            NodeId node = queue.remove();
            for (ResidualEdge edge : outgoing.get(node)) {
                if (forwardOnly && edge.id().direction() == ResidualDirection.BACKWARD) {
                    continue;
                }
                if (capacities.get(edge.id()) > 0 && visited.add(edge.to())) {
                    parent.put(edge.to(), edge);
                    queue.add(edge.to());
                }
            }
        }
        if (!visited.contains(graph.sink())) {
            return Optional.empty();
        }
        List<ResidualEdgeId> path = new ArrayList<>();
        for (NodeId node = graph.sink(); !node.equals(graph.source());) {
            ResidualEdge edge = parent.get(node);
            path.add(edge.id());
            node = edge.from();
        }
        Collections.reverse(path);
        return Optional.of(new ReferenceAugmentation(path, bottleneck(path)));
    }

    ReferenceAugmentation push(List<ResidualEdgeId> path) {
        ReferenceAugmentation step = new ReferenceAugmentation(path, bottleneck(path));
        apply(step);
        return step;
    }

    void apply(ReferenceAugmentation step) {
        if (step == null) {
            throw new IllegalArgumentException("Reference step must not be null");
        }
        if (bottleneck(step.path()) != step.bottleneck()) {
            throw new IllegalArgumentException("Reference step must use the full current bottleneck");
        }
        for (ResidualEdgeId id : step.path()) {
            ResidualEdgeId opposite = new ResidualEdgeId(id.edgeId(),
                    id.direction() == ResidualDirection.FORWARD
                            ? ResidualDirection.BACKWARD : ResidualDirection.FORWARD);
            capacities.put(id, capacities.get(id) - step.bottleneck());
            capacities.put(opposite, capacities.get(opposite) + step.bottleneck());
        }
        flow += step.bottleneck();
    }

    private int bottleneck(List<ResidualEdgeId> path) {
        if (path == null || path.isEmpty()) {
            throw new IllegalArgumentException("Reference path must not be null or empty");
        }
        NodeId current = graph.source();
        Set<NodeId> visited = new HashSet<>();
        visited.add(current);
        int minimum = Integer.MAX_VALUE;
        for (ResidualEdgeId id : path) {
            ResidualEdge edge = edges.get(id);
            if (edge == null || !edge.from().equals(current) || !visited.add(edge.to())) {
                throw new IllegalArgumentException("Reference path must be a simple connected path in this network");
            }
            current = edge.to();
            minimum = Math.min(minimum, capacities.get(id));
        }
        if (!current.equals(graph.sink()) || minimum <= 0) {
            throw new IllegalArgumentException("Reference path must reach the sink through positive capacities");
        }
        return minimum;
    }
}
