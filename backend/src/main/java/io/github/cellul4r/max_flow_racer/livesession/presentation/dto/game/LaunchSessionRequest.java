package io.github.cellul4r.max_flow_racer.livesession.presentation.dto.game;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Which saved configuration to launch. Only presence and sign are checked
 * here; the use case checks that the host owns it.
 */
public record LaunchSessionRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull @Positive Long configurationId) {
}
