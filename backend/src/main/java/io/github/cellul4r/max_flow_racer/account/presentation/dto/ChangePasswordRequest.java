package io.github.cellul4r.max_flow_racer.account.presentation.dto;

import io.github.cellul4r.max_flow_racer.account.domain.Password;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The current and the new password a person typed. Not checked here: the use
 * case answers a missing or wrong value with a sentence for that input.
 * {@link #toString()} hides both, because Spring writes the whole request to
 * the log when debug logging is on.
 */
public record ChangePasswordRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "password", example = "blue-river7")
        String currentPassword,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "password", example = "green-lake8",
                description = "With a number and a special character.",
                minLength = Password.MIN_LENGTH, maxLength = Password.MAX_LENGTH)
        String newPassword) {

    @Override
    public String toString() {
        return "ChangePasswordRequest[currentPassword=<hidden>, newPassword=<hidden>]";
    }
}
