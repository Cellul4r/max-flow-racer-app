package io.github.cellul4r.max_flow_racer.problem.domain;

import java.time.Instant;
import java.util.List;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.Edge;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;

/** Small hand-built saved problems for tests that do not care about generation. */
public final class SavedProblemFixtures {
    public static final Instant CREATED_AT = Instant.parse("2026-11-30T09:15:30.123456Z");
    public static final String GENERATOR_VERSION = "dag-v1";

    private SavedProblemFixtures() {
    }

    /** S(1) -> 2 -> T(3) with capacities 3 and 5. */
    public static FlowNetwork network() {
        NodeId source = new NodeId(1);
        NodeId middle = new NodeId(2);
        NodeId sink = new NodeId(3);
        return new FlowNetwork(
                List.of(source, middle, sink),
                List.of(new Edge(new EdgeId(1), source, middle, 3), new Edge(new EdgeId(2), middle, sink, 5)),
                source,
                sink);
    }

    public static SavedProblem savedProblem(long id) {
        return new SavedProblem(id, Difficulty.EASY, 42, GENERATOR_VERSION, CREATED_AT, network());
    }
}
