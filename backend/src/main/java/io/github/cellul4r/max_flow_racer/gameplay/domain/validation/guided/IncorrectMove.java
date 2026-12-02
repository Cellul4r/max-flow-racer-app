package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

/**
 * Why a well-formed move is wrong in Guided Mode: the editor stage to fix, the
 * residual edge involved when there is one (to highlight its field), and a
 * player-facing message that never states the correct value.
 */
public record IncorrectMove(MoveStage stage, Optional<ResidualEdgeId> residualEdge, String message) {
    public IncorrectMove {
        if (stage == null || residualEdge == null || message == null || message.isBlank()) {
            throw new IllegalArgumentException("Incorrect move stage, residual edge, and message must be present");
        }
    }

    static IncorrectMove at(MoveStage stage, ResidualEdgeId residualEdge, String message) {
        return new IncorrectMove(stage, Optional.of(residualEdge), message);
    }
}
