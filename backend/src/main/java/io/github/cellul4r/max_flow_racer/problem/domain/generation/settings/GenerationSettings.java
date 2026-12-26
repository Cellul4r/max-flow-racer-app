package io.github.cellul4r.max_flow_racer.problem.domain.generation.settings;

public record GenerationSettings(
        int nodeCount,
        int edgeCount,
        int minCapacity,
        int maxCapacity,
        int minAugmentations,
        int maxAugmentations,
        CancellationPolicy cancellationPolicy) {

    public GenerationSettings {
        if (nodeCount < 3) {
            throw new IllegalArgumentException("Generated networks must have at least three nodes");
        }
        long maxEdges = (long) nodeCount * (nodeCount - 1) / 2 - 1;
        if (edgeCount < nodeCount - 1 || edgeCount > maxEdges) {
            throw new IllegalArgumentException("Edge count is infeasible for a useful DAG without a direct source-to-sink edge");
        }
        if (minCapacity <= 0 || maxCapacity < minCapacity) {
            throw new IllegalArgumentException("Capacity bounds must be positive and ordered");
        }
        if (minAugmentations <= 0 || maxAugmentations < minAugmentations) {
            throw new IllegalArgumentException("Augmentation bounds must be positive and ordered");
        }
        if (cancellationPolicy == null) {
            throw new IllegalArgumentException("Cancellation policy must not be null");
        }
    }
}
