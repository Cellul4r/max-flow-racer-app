package io.github.cellul4r.max_flow_racer.gameplay.presentation.dto;

import java.util.List;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * "Here is where you are now", after a move, Undo, Redo, a jump, or Restart:
 * the revision and head the next action sends, and the player's graph to
 * redraw. It carries no correctness information (FR-075).
 */
public record AttemptReplyResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long revision,
        @Schema(description = "The current step; null at Start") Integer head,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ResidualCapacityResponse> snapshot) {

    public static AttemptReplyResponse from(AttemptReply reply) {
        return new AttemptReplyResponse(reply.revision(), reply.head().map(StepId::value).orElse(null),
                ResidualCapacityResponse.from(reply.snapshot()));
    }
}
