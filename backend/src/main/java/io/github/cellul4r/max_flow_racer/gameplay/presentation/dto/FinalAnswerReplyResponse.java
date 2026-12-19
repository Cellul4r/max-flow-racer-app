package io.github.cellul4r.max_flow_racer.gameplay.presentation.dto;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.FinalAnswerReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswerFailure;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The verdict on a final answer. A right answer finishes the attempt and has
 * no failure; a wrong one names only the first part that failed, with its
 * sentence, and the player keeps solving.
 */
public record FinalAnswerReplyResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long revision,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) AttemptStatus status,
        @Schema(description = "The first part that failed; null when the answer is right") FinalAnswerFailure failure,
        @Schema(description = "What failed, for the player; null when the answer is right") String message) {

    public static FinalAnswerReplyResponse from(FinalAnswerReply reply) {
        return new FinalAnswerReplyResponse(reply.revision(), reply.status(), reply.failure().orElse(null),
                reply.failure().map(FinalAnswerFailure::message).orElse(null));
    }
}
