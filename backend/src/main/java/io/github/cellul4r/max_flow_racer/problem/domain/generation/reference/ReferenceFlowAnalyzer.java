package io.github.cellul4r.max_flow_racer.problem.domain.generation.reference;

import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class ReferenceFlowAnalyzer {
    public ReferenceAnalysis analyze(FlowNetwork graph) {
        ResidualState state = new ResidualState(graph);
        List<ReferenceAugmentation> trace = new ArrayList<>();
        Optional<ReferenceAugmentation> next = state.next(false);
        while (next.isPresent()) {
            ReferenceAugmentation step = next.orElseThrow();
            state.apply(step);
            trace.add(step);
            next = state.next(false);
        }
        return new ReferenceAnalysis(state.flow(), trace);
    }

    ResidualState replay(FlowNetwork graph, List<ReferenceAugmentation> prefix) {
        if (prefix == null) {
            throw new IllegalArgumentException("Reference prefix must not be null");
        }
        ResidualState state = new ResidualState(graph);
        for (ReferenceAugmentation step : prefix) {
            state.apply(step);
        }
        return state;
    }
}
