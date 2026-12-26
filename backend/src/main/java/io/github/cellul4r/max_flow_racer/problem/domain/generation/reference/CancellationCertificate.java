package io.github.cellul4r.max_flow_racer.problem.domain.generation.reference;

import java.util.List;
import java.util.Objects;

/** A replayable trap witness, not a claim that every solution needs cancellation. */
public record CancellationCertificate(List<ReferenceAugmentation> prefix, long flowAfterPrefix) {
    public CancellationCertificate {
        if (prefix == null || prefix.isEmpty() || prefix.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Cancellation prefix must contain non-null steps");
        }
        if (flowAfterPrefix <= 0
                || prefix.stream().mapToLong(ReferenceAugmentation::bottleneck).sum() != flowAfterPrefix) {
            throw new IllegalArgumentException("Cancellation prefix must account for its positive flow");
        }
        prefix = List.copyOf(prefix);
    }
}
