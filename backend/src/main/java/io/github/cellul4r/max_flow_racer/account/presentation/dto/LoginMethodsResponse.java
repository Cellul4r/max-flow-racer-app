package io.github.cellul4r.max_flow_racer.account.presentation.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** The ways to log in besides a password, so the login page shows only buttons that work. */
public record LoginMethodsResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
                description = "Whether GET /api/login/google sends the browser to Google") boolean google) {
}
