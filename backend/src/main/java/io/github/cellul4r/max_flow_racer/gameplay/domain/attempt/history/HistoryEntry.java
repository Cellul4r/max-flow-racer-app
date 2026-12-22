package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;

/**
 * One row of the move list the player sees (US4). {@code number} is the
 * position on the visible line; {@code step} is what "Continue from here" sends;
 * {@code move} is the stored move (residual edge IDs, not display text);
 * {@code current} marks the head and {@code undone} the Redo-able rows after it.
 * There is deliberately no correctness field (FR-075).
 */
public record HistoryEntry(int number, StepId step, AugmentationMove move, boolean current, boolean undone) {
    public HistoryEntry {
        if (number <= 0 || step == null || move == null) {
            throw new IllegalArgumentException("History entry needs a positive number, a step, and a move");
        }
        if (current && undone) {
            throw new IllegalArgumentException("The current move cannot also be undone");
        }
    }
}
