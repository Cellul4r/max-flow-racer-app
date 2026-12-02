package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command;

/** Go forward to the next undone move on the visible line. */
public record RedoAugmentation(ClientActionId clientActionId, long expectedRevision) implements AttemptCommand {
    public RedoAugmentation {
        AttemptCommand.requireCommon(clientActionId, expectedRevision);
    }
}
