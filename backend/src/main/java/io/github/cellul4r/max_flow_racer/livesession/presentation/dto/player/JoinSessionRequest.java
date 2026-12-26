package io.github.cellul4r.max_flow_racer.livesession.presentation.dto.player;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The game PIN and the nickname a player typed. Not checked here: the use
 * case answers a missing or unusable value with a sentence for that input.
 */
public record JoinSessionRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "012345", pattern = "^[0-9]{6}$")
        String joinCode,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "Alex", minLength = 1, maxLength = 15)
        String nickname) {
}
