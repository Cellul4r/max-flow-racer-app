package io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence;

import java.util.List;

import io.github.cellul4r.max_flow_racer.problem.domain.SavedProblem;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GeneratedProblem;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.Edge;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;
import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.entity.GraphNodeEntity;
import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.entity.GraphProblemEntity;
import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.entity.NodeRole;

/**
 * Maps a generated problem to the columns the schema stores: owner,
 * difficulty, requested seed, generator version, reference maximum flow, and
 * the graph with its list order. The requested seed is stored because
 * {@code GraphGenerator.generate(difficulty, requestedSeed)} under the same
 * generator version deterministically reproduces the accepted candidate seed,
 * attempts, fallback, settings, reference trace, and cancellation certificate,
 * none of which are persisted.
 */
public final class GraphProblemEntityMapper {
    private GraphProblemEntityMapper() {
    }

    public static GraphProblemEntity toEntity(long ownerUserId, GeneratedProblem problem) {
        if (problem == null) {
            throw new IllegalArgumentException("Generated problem must not be null");
        }
        FlowNetwork graph = problem.graph();
        GraphProblemEntity entity = new GraphProblemEntity(ownerUserId, problem.difficulty(),
                problem.provenance().requestedSeed(), problem.provenance().generatorVersion(),
                problem.referenceAnalysis().maxFlow());

        List<NodeId> nodes = graph.nodes();
        for (int index = 0; index < nodes.size(); index++) {
            NodeId node = nodes.get(index);
            entity.addNode(node.value(), index + 1, role(graph, node));
        }
        List<Edge> edges = graph.edges();
        for (int index = 0; index < edges.size(); index++) {
            Edge edge = edges.get(index);
            entity.addEdge(edge.id().value(), index + 1, edge.from().value(), edge.to().value(), edge.capacity());
        }
        return entity;
    }

    /**
     * Rebuilds a saved problem in stored node and edge order, without its owner
     * or reference maximum flow. Must run inside the transaction that loaded the
     * entity, because it reads the lazy nodes and edges. The schema allows at
     * most one source and one sink, not exactly one, so a missing terminal fails
     * here; FlowNetwork checks the rest of the graph.
     */
    public static SavedProblem toDomain(GraphProblemEntity entity) {
        List<GraphNodeEntity> storedNodes = entity.getNodes();
        List<NodeId> nodes = storedNodes.stream()
                .map(node -> new NodeId(node.getNodeKey()))
                .toList();
        List<Edge> edges = entity.getEdges().stream()
                .map(edge -> new Edge(new EdgeId(edge.getEdgeKey()), new NodeId(edge.getFromNodeKey()),
                        new NodeId(edge.getToNodeKey()), edge.getCapacity()))
                .toList();
        FlowNetwork graph = new FlowNetwork(nodes, edges,
                terminal(entity.getId(), storedNodes, NodeRole.SOURCE),
                terminal(entity.getId(), storedNodes, NodeRole.SINK));
        return new SavedProblem(entity.getId(), entity.getDifficulty(), entity.getGenerationSeed(),
                entity.getGeneratorVersion(), entity.getCreatedAt(), graph);
    }

    private static NodeId terminal(long problemId, List<GraphNodeEntity> nodes, NodeRole role) {
        return nodes.stream()
                .filter(node -> node.getRole() == role)
                .map(node -> new NodeId(node.getNodeKey()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Stored problem " + problemId + " has no " + role + " node"));
    }

    private static NodeRole role(FlowNetwork graph, NodeId node) {
        if (node.equals(graph.source())) {
            return NodeRole.SOURCE;
        }
        if (node.equals(graph.sink())) {
            return NodeRole.SINK;
        }
        return NodeRole.INTERNAL;
    }
}
