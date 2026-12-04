package io.github.cellul4r.max_flow_racer.livesession.presentation.dto;

import io.github.cellul4r.max_flow_racer.livesession.domain.RoundState;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One frozen round of a session. Named apart from the configuration's
 * {@code Round} schema, because OpenAPI schemas are named by simple class name.
 */
public record SessionRoundResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int roundNumber,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long problemId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int timeLimitMinutes,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) RoundState state) {
}
