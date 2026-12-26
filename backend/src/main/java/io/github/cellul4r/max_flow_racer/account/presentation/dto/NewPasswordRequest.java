package io.github.cellul4r.max_flow_racer.account.presentation.dto;

import io.github.cellul4r.max_flow_racer.account.domain.Password;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The secret of the link in the email, and the password a person typed. The
 * use case checks both. {@link #toString()} hides them, because debug logging
 * writes whole requests.
 */
public record NewPasswordRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8",
                description = "What stands after the # in the link.")
        String token,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "password", example = "green-lake8",
                description = "With a number and a special character.",
                minLength = Password.MIN_LENGTH, maxLength = Password.MAX_LENGTH)
        String newPassword) {

    @Override
    public String toString() {
        return "NewPasswordRequest[token=<hidden>, newPassword=<hidden>]";
    }
}
