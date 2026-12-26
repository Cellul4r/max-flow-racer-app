package io.github.cellul4r.max_flow_racer.account.presentation.dto;

import io.github.cellul4r.max_flow_racer.account.domain.Email;

import io.swagger.v3.oas.annotations.media.Schema;

/** The email a person typed after "Forgot password?". The use case checks it. */
public record ForgotPasswordRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "email", example = "ann@school.com",
                maxLength = Email.MAX_LENGTH)
        String email) {
}
