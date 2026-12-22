package io.github.cellul4r.max_flow_racer.livesession.presentation.dto.results;

import java.util.List;

import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.swagger.v3.oas.annotations.media.Schema;

/** One player's line in the standings: their total and their points in each ended round, in round order. */
public record StandingResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int rank,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long playerId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String nickname,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Avatar avatar,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int totalPoints,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<RoundPointsResponse> rounds) {
}
