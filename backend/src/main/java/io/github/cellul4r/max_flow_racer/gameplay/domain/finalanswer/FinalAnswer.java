package io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer;

import java.util.Set;

import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;

/**
 * The player's final answer as typed (FR-060): the maximum-flow value, the
 * source side S of their minimum cut, and the original edges they cut. A record
 * because it is pure input data: two answers with the same values are the same
 * answer, which lets a retried submission be recognised. The sets are copied,
 * so an answer cannot change after it has been checked. Whether the numbers
 * and IDs fit the problem is decided by {@link FinalAnswerChecker}, not here.
 */
public record FinalAnswer(int flow, Set<NodeId> sourceSide, Set<EdgeId> cutEdges) {
    public FinalAnswer {
        sourceSide = copyWithoutNulls(sourceSide, "Source side");
        cutEdges = copyWithoutNulls(cutEdges, "Cut edges");
    }

    // Set.copyOf rejects nulls with NullPointerException; check first to keep one exception type.
    private static <T> Set<T> copyWithoutNulls(Set<T> values, String name) {
        if (values == null) {
            throw new IllegalArgumentException(name + " must not be null");
        }
        for (T value : values) {
            if (value == null) {
                throw new IllegalArgumentException(name + " must not contain null entries");
            }
        }
        return Set.copyOf(values);
    }
}
