package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswer;

/**
 * Submit the final answer for the moves from Start to the step the client
 * believes is current ({@code expectedHead}, empty = Start), so an answer
 * written for a stale position is rejected rather than marked against
 * different moves.
 */
public record SubmitFinalAnswer(ClientActionId clientActionId, long expectedRevision,
        Optional<StepId> expectedHead, FinalAnswer answer) implements AttemptCommand {
    public SubmitFinalAnswer {
        AttemptCommand.requireCommon(clientActionId, expectedRevision);
        if (expectedHead == null || answer == null) {
            throw new IllegalArgumentException("Expected head and answer must not be null");
        }
    }
}
