package io.github.cellul4r.max_flow_racer.account.presentation.dto;

import java.time.Instant;

import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.LoginLifetime;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Who is logged in and until when, so the page can warn before the login
 * ends. {@code loginEndsAt} is the latest end; without activity it ends
 * sooner. {@code canExtend} is false once it was extended. {@code serverTime}
 * is when the server answered, so the page can count down even when the
 * computer's clock is wrong.
 */
public record LoginResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "ann@school.com") String email,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant loginEndsAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean canExtend,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant serverTime) {

    public static LoginResponse from(Account account, LoginLifetime login, Instant serverTime) {
        return new LoginResponse(account.email().value(), login.endsAt(), login.canExtend(), serverTime);
    }
}
