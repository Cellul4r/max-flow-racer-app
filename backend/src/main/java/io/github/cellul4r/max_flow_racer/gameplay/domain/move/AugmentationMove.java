package io.github.cellul4r.max_flow_racer.gameplay.domain.move;

import java.util.List;

import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.MoveStructureChecker;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

/**
 * One submitted move as the player typed it: the ordered residual edges of the
 * path, the bottleneck, and only the residual edges they edited. A record
 * because it is pure input data: two moves with the same values are the same
 * move, which later lets a repeated request be recognised. The lists are
 * copied, so a move cannot change after it has been checked. Whether the move
 * is well-formed is decided by {@link MoveStructureChecker}, not here.
 */
public record AugmentationMove(List<ResidualEdgeId> path, int bottleneck, List<ResidualEdit> edits) {
    public AugmentationMove {
        path = copyWithoutNulls(path, "Move path");
        edits = copyWithoutNulls(edits, "Move edits");
    }

    // List.copyOf rejects nulls with NullPointerException; check first to keep one exception type.
    private static <T> List<T> copyWithoutNulls(List<T> values, String name) {
        if (values == null) {
            throw new IllegalArgumentException(name + " must not be null");
        }
        for (T value : values) {
            if (value == null) {
                throw new IllegalArgumentException(name + " must not contain null entries");
            }
        }
        return List.copyOf(values);
    }
}
