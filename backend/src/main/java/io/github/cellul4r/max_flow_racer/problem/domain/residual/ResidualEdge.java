package io.github.cellul4r.max_flow_racer.problem.domain.residual;

import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;

public record ResidualEdge(
        ResidualEdgeId id,
        NodeId from,
        NodeId to,
        int capacity) {
    public ResidualEdge {
        if (id == null) {
            throw new IllegalArgumentException("Residual edge ID must not be null");
        }
        if (from == null) {
            throw new IllegalArgumentException("Residual edge start node must not be null");
        }
        if (to == null) {
            throw new IllegalArgumentException("Residual edge end node must not be null");
        }
        if (capacity < 0) {
            throw new IllegalArgumentException("Residual edge capacity must not be negative: " + capacity);
        }
    }
}
