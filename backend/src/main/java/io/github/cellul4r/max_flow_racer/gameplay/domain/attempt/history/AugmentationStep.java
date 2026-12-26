package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;

/**
 * One accepted move, stored for good: the step it followed (empty = Start), the
 * move exactly as typed, and the player's full snapshot after it. Steps are
 * never changed or deleted, including abandoned ones.
 */
public record AugmentationStep(StepId id, Optional<StepId> parent, AugmentationMove move, PlayerSnapshot snapshot) {
    public AugmentationStep {
        if (id == null || parent == null || move == null || snapshot == null) {
            throw new IllegalArgumentException("Step ID, parent, move, and snapshot must not be null");
        }
    }
}
