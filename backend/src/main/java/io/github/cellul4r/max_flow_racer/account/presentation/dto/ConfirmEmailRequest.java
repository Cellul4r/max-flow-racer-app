package io.github.cellul4r.max_flow_racer.account.presentation.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** The secret of the link in the email. {@link #toString()} hides it, because debug logging writes whole requests. */
public record ConfirmEmailRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8",
                description = "What stands after the # in the link.")
        String token) {

    @Override
    public String toString() {
        return "ConfirmEmailRequest[token=<hidden>]";
    }
}
