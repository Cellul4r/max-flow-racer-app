package io.github.cellul4r.max_flow_racer.gameplay.domain;

import java.util.Optional;

/** "Continue from here": jump to any step on the visible line, or to Start when {@code target} is empty. */
public record MoveToStep(ClientActionId clientActionId, long expectedRevision, Optional<StepId> target)
        implements AttemptCommand {
    public MoveToStep {
        AttemptCommand.requireCommon(clientActionId, expectedRevision);
        if (target == null) {
            throw new IllegalArgumentException("Target must not be null");
        }
    }
}
