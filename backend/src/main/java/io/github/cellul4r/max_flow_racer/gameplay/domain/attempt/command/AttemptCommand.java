package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command;

/**
 * A player action on an attempt. Every command carries the client's action ID
 * (for retries) and the revision the client last saw (for stale-client checks).
 * Commands are records, so a retry is recognised by comparing values.
 */
public sealed interface AttemptCommand
        permits SubmitAugmentation, UndoAugmentation, RedoAugmentation, MoveToStep, RestartAttempt,
        SubmitFinalAnswer {

    ClientActionId clientActionId();

    long expectedRevision();

    static void requireCommon(ClientActionId clientActionId, long expectedRevision) {
        if (clientActionId == null) {
            throw new IllegalArgumentException("Client action ID must not be null");
        }
        if (expectedRevision < 0) {
            throw new IllegalArgumentException("Expected revision must not be negative: " + expectedRevision);
        }
    }
}
