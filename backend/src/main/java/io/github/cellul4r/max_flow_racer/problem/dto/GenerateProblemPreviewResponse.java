package io.github.cellul4r.max_flow_racer.problem.dto;

import java.util.List;

import io.github.cellul4r.max_flow_racer.problem.application.GenerateProblemPreviewUseCase;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;

public record GenerateProblemPreviewResponse(
        Difficulty difficulty,
        String requestedSeed,
        String generatorVersion,
        Graph graph) {

    public record Graph(
            List<Node> nodes,
            List<Edge> edges,
            long source,
            long sink) {
    }

    public record Node(long id, String label) {
    }

    public record Edge(long id, long from, long to, long capacity) {
    }

    public static GenerateProblemPreviewResponse from(
            GenerateProblemPreviewUseCase.Result result) {

        return new GenerateProblemPreviewResponse(
                result.difficulty(),
                String.valueOf(result.requestedSeed()),
                result.generatorVersion(),
                new Graph(
                        result.graph().nodes().stream()
                                .map(node -> new Node(node.value(), labelFor(node, result.graph())))
                                .toList(),
                        result.graph().edges().stream()
                                .map(edge -> new Edge(edge.id().value(), edge.from().value(), edge.to().value(),
                                        edge.capacity()))
                                .toList(),
                        result.graph().source().value(),
                        result.graph().sink().value()));
    }

    private static String labelFor(NodeId node, FlowNetwork graph) {
        if (node.equals(graph.source())) {
            return "S";
        } else if (node.equals(graph.sink())) {
            return "T";
        } else {
            return Long.toString(node.value());
        }
    }
}
