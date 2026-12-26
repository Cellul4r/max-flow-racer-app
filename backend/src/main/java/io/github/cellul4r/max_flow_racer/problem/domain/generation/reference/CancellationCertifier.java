package io.github.cellul4r.max_flow_racer.problem.domain.generation.reference;

import io.github.cellul4r.max_flow_racer.problem.domain.graph.Edge;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualDirection;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class CancellationCertifier {
    private final ReferenceFlowAnalyzer analyzer = new ReferenceFlowAnalyzer();

    public Optional<CancellationCertificate> find(FlowNetwork graph, ReferenceAnalysis analysis) {
        if (graph.nodes().size() < 4) {
            return Optional.empty();
        }
        NodeId a = graph.nodes().get(1);
        NodeId b = graph.nodes().get(2);
        List<ResidualEdgeId> initialPath = new ArrayList<>();
        for (List<NodeId> pair : List.of(List.of(graph.source(), a), List.of(a, b), List.of(b, graph.sink()))) {
            Optional<Edge> edge = graph.edges().stream()
                    .filter(value -> value.from().equals(pair.getFirst()) && value.to().equals(pair.getLast()))
                    .findFirst();
            if (edge.isEmpty()) {
                return Optional.empty();
            }
            initialPath.add(new ResidualEdgeId(edge.orElseThrow().id(), ResidualDirection.FORWARD));
        }
        ResidualState state = new ResidualState(graph);
        List<ReferenceAugmentation> prefix = new ArrayList<>();
        prefix.add(state.push(initialPath));
        Optional<ReferenceAugmentation> next = state.next(true);
        while (next.isPresent()) {
            ReferenceAugmentation step = next.orElseThrow();
            state.apply(step);
            prefix.add(step);
            next = state.next(true);
        }
        if (state.flow() >= analysis.maxFlow()) {
            return Optional.empty();
        }
        return Optional.of(new CancellationCertificate(prefix, state.flow()));
    }

    public boolean isValid(FlowNetwork graph, CancellationCertificate certificate, long maximumFlow) {
        if (graph == null || certificate == null || certificate.flowAfterPrefix() >= maximumFlow) {
            return false;
        }
        if (certificate.prefix().stream().flatMap(step -> step.path().stream())
                .anyMatch(id -> id.direction() == ResidualDirection.BACKWARD)) {
            return false;
        }
        try {
            ResidualState state = analyzer.replay(graph, certificate.prefix());
            return state.next(true).isEmpty();
        } catch (IllegalArgumentException invalidPrefix) {
            return false;
        }
    }
}
