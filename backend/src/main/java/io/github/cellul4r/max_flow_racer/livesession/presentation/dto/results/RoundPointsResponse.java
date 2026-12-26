package io.github.cellul4r.max_flow_racer.livesession.presentation.dto.results;

import io.swagger.v3.oas.annotations.media.Schema;

/** A player's points in one ended round. */
public record RoundPointsResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int roundNumber,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int points) {
}
