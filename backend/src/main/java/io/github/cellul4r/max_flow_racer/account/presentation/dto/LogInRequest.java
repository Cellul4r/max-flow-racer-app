package io.github.cellul4r.max_flow_racer.account.presentation.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The email and the password a person typed to log in. It names no rules for
 * them, because a wrong login never says what is wrong. {@link #toString()}
 * hides the password, because Spring writes the whole request to the log when
 * debug logging is on.
 */
public record LogInRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "email", example = "ann@school.com")
        String email,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "password", example = "blue-river7")
        String password) {

    @Override
    public String toString() {
        return "LogInRequest[email=" + email + ", password=<hidden>]";
    }
}
