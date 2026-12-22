package io.github.cellul4r.max_flow_racer.problem.dto;

import java.util.List;

import io.github.cellul4r.max_flow_racer.problem.application.GenerateProblemPreviewUseCase;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;
import io.swagger.v3.oas.annotations.media.Schema;

public record GenerateProblemPreviewResponse(
        Difficulty difficulty,
        String requestedSeed,
        String generatorVersion,
        Graph graph) {

    /** Graph shape shared by problem previews and saved problems, so the frontend draws both alike. */
    public record Graph(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<Node> nodes,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<Edge> edges,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long source,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long sink) {

        /** Keeps node and edge order; labels the source S, the sink T, and other nodes by number. */
        public static Graph from(FlowNetwork graph) {
            return new Graph(
                    graph.nodes().stream()
                            .map(node -> new Node(node.value(), labelFor(node, graph)))
                            .toList(),
                    graph.edges().stream()
                            .map(edge -> new Edge(edge.id().value(), edge.from().value(), edge.to().value(),
                                    edge.capacity()))
                            .toList(),
                    graph.source().value(),
                    graph.sink().value());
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

    public record Node(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long id,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String label) {
    }

    public record Edge(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long id,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long from,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long to,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long capacity) {
    }

    public static GenerateProblemPreviewResponse from(
            GenerateProblemPreviewUseCase.Result result) {

        return new GenerateProblemPreviewResponse(
                result.difficulty(),
                String.valueOf(result.requestedSeed()),
                result.generatorVersion(),
                Graph.from(result.graph()));
    }
}
