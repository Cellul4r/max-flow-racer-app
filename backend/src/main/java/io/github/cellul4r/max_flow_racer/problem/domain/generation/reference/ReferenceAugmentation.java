package io.github.cellul4r.max_flow_racer.problem.domain.generation.reference;

import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

import java.util.List;
import java.util.Objects;

/** A computed reference step, never an unvalidated player submission. */
public record ReferenceAugmentation(List<ResidualEdgeId> path, int bottleneck) {
    public ReferenceAugmentation {
        if (path == null || path.isEmpty() || path.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Reference path must contain non-null residual edge IDs");
        }
        if (bottleneck <= 0) {
            throw new IllegalArgumentException("Reference bottleneck must be positive");
        }
        path = List.copyOf(path);
    }
}
