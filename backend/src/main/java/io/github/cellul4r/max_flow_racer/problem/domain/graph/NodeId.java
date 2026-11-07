package io.github.cellul4r.max_flow_racer.problem.domain.graph;

public record NodeId(long value) {
    public NodeId {
        if (value <= 0) {
            throw new IllegalArgumentException("Node ID must be positive: " + value);
        }
    }
}
