package io.github.cellul4r.max_flow_racer.problem.domain.generation.reference;

import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualDirection;

import java.util.List;
import java.util.Objects;

/** Private backend analysis; it is not a frontend response DTO. */
public record ReferenceAnalysis(long maxFlow, List<ReferenceAugmentation> augmentations) {
    public ReferenceAnalysis {
        if (maxFlow < 0) {
            throw new IllegalArgumentException("Reference maximum flow must not be negative");
        }
        if (augmentations == null || augmentations.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Reference trace must contain non-null steps");
        }
        if (augmentations.stream().mapToLong(ReferenceAugmentation::bottleneck).sum() != maxFlow) {
            throw new IllegalArgumentException("Reference trace must account for the maximum flow");
        }
        augmentations = List.copyOf(augmentations);
    }

    public int augmentationCount() {
        return augmentations.size();
    }

    public boolean usesBackwardEdges() {
        return augmentations.stream().flatMap(step -> step.path().stream())
                .anyMatch(id -> id.direction() == ResidualDirection.BACKWARD);
    }
}
