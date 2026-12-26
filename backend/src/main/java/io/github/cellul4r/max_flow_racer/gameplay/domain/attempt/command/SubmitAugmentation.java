package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;

/**
 * Submit a move after the step the client believes is current
 * ({@code expectedHead}, empty = Start), so a move from a stale position is
 * rejected rather than attached to the wrong step.
 */
public record SubmitAugmentation(ClientActionId clientActionId, long expectedRevision,
        Optional<StepId> expectedHead, AugmentationMove move) implements AttemptCommand {
    public SubmitAugmentation {
        AttemptCommand.requireCommon(clientActionId, expectedRevision);
        if (expectedHead == null || move == null) {
            throw new IllegalArgumentException("Expected head and move must not be null");
        }
    }
}
