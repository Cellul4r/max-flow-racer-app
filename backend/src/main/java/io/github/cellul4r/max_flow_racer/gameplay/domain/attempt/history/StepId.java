package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history;

/**
 * A step's per-attempt number: 1, 2, 3... in creation order, never reused.
 * Stored as {@code augmentation_step.step_number}; head and tail refer to it.
 */
public record StepId(int value) {
    public StepId {
        if (value <= 0) {
            throw new IllegalArgumentException("Step number must be positive: " + value);
        }
    }
}
