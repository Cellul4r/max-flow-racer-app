package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswerFailure;

/**
 * The verdict on a final answer. An empty {@code failure} means the answer is
 * correct and {@code status} is {@link AttemptStatus#VERIFIED_FINISHED};
 * otherwise it names only the first part that failed and the player is still
 * {@link AttemptStatus#SOLVING}. Nothing else is revealed, in either mode.
 */
public record FinalAnswerReply(long revision, AttemptStatus status, Optional<FinalAnswerFailure> failure)
        implements AttemptResult {
    public FinalAnswerReply {
        if (revision < 0 || status == null || failure == null) {
            throw new IllegalArgumentException("Reply needs a non-negative revision, a status, and a failure");
        }
    }
}
