package io.github.cellul4r.max_flow_racer.account.presentation.dto;

import io.github.cellul4r.max_flow_racer.account.domain.Email;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The right email, and the password of the account. The use case checks both.
 * {@link #toString()} hides the password, because debug logging writes whole
 * requests.
 */
public record CorrectEmailRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "email", example = "ann@school.com",
                maxLength = Email.MAX_LENGTH)
        String email,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "password", example = "blue-river7")
        String currentPassword) {

    @Override
    public String toString() {
        return "CorrectEmailRequest[email=" + email + ", currentPassword=<hidden>]";
    }
}
