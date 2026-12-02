package io.github.cellul4r.max_flow_racer.problem.domain.residual;

import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;

public record ResidualEdgeId(
        EdgeId edgeId,
        ResidualDirection direction) {
    public ResidualEdgeId {
        if (edgeId == null) {
            throw new IllegalArgumentException("Edge ID must not be null");
        }
        if (direction == null) {
            throw new IllegalArgumentException("Residual direction must not be null");
        }
    }

    /** The other residual edge of the same original edge: forward becomes backward and backward becomes forward. */
    public ResidualEdgeId opposite() {
        return new ResidualEdgeId(edgeId,
                direction == ResidualDirection.FORWARD ? ResidualDirection.BACKWARD : ResidualDirection.FORWARD);
    }
}
