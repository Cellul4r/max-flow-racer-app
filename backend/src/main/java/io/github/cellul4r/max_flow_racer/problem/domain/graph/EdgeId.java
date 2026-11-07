package io.github.cellul4r.max_flow_racer.problem.domain.graph;

public record EdgeId(long value) {
    public EdgeId {
        if (value <= 0) {
            throw new IllegalArgumentException("Edge ID must be positive: " + value);
        }
    }
}
