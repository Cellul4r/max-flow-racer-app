package io.github.cellul4r.max_flow_racer.account.presentation.dto;

import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.Password;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The email and the password a person typed to register. Not checked here:
 * the use case answers a missing or wrong value with a sentence for that
 * input. {@link #toString()} hides the password, because Spring writes the
 * whole request to the log when debug logging is on.
 */
public record RegisterAccountRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "email", example = "ann@school.com",
                maxLength = Email.MAX_LENGTH)
        String email,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "password", example = "blue-river7",
                description = "With a number and a special character.",
                minLength = Password.MIN_LENGTH, maxLength = Password.MAX_LENGTH)
        String password) {

    @Override
    public String toString() {
        return "RegisterAccountRequest[email=" + email + ", password=<hidden>]";
    }
}
