package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command;

/** Challenge Mode only: go back to the original graph and clear Redo; stored moves are kept. */
public record RestartAttempt(ClientActionId clientActionId, long expectedRevision) implements AttemptCommand {
    public RestartAttempt {
        AttemptCommand.requireCommon(clientActionId, expectedRevision);
    }
}
