package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command;

/** Go back to the previous move; the undone move can be redone until a new move is made. */
public record UndoAugmentation(ClientActionId clientActionId, long expectedRevision) implements AttemptCommand {
    public UndoAugmentation {
        AttemptCommand.requireCommon(clientActionId, expectedRevision);
    }
}
