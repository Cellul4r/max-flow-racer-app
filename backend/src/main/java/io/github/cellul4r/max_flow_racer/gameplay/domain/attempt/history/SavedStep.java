package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;

/**
 * A stored step as it comes back from storage: its number, the step it
 * followed (empty = Start), and the move exactly as typed. It has no snapshot:
 * {@link AttemptHistory#restore} rebuilds each one from its parent's, which
 * gives the player's exact values back (FR-055, FR-072).
 */
public record SavedStep(StepId id, Optional<StepId> parent, AugmentationMove move) {

    public SavedStep {
        if (id == null || parent == null || move == null) {
            throw new IllegalArgumentException("Saved step ID, parent, and move must not be null");
        }
    }
}
