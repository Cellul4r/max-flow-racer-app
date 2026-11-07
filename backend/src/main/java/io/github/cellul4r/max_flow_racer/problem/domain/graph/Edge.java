package io.github.cellul4r.max_flow_racer.problem.domain.graph;

public record Edge(
        EdgeId id,
        NodeId from,
        NodeId to,
        int capacity) {
    public Edge {
        if (id == null) {
            throw new IllegalArgumentException("Edge ID must not be null");
        }
        if (from == null) {
            throw new IllegalArgumentException("Edge start node must not be null");
        }
        if (to == null) {
            throw new IllegalArgumentException("Edge end node must not be null");
        }
        if (capacity <= 0) {
            throw new IllegalArgumentException("Edge capacity must be greater than zero: " + capacity);
        }
    }
}
