package io.github.cellul4r.max_flow_racer.gameplay.domain.move;

import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.MoveStructureChecker;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

/**
 * One residual edge the player edited, with the number exactly as typed. A
 * record because it is pure input data compared by value. Only a missing edge
 * is rejected here; the number's range is checked by {@link MoveStructureChecker},
 * which can name the edge in its message.
 */
public record ResidualEdit(ResidualEdgeId residualEdge, int capacity) {
    public ResidualEdit {
        if (residualEdge == null) {
            throw new IllegalArgumentException("Edited residual edge must not be null");
        }
    }
}
