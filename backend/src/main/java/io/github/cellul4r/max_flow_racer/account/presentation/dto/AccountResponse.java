package io.github.cellul4r.max_flow_racer.account.presentation.dto;

import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.swagger.v3.oas.annotations.media.Schema;

/** What the page needs to know about an account. The ID stays inside, because it would show how many accounts exist. */
public record AccountResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "ann@school.com") String email) {

    public static AccountResponse from(Account account) {
        return new AccountResponse(account.email().value());
    }
}
