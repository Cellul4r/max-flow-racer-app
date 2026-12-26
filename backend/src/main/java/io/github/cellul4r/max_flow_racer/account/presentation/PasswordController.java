package io.github.cellul4r.max_flow_racer.account.presentation;

import java.time.Clock;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.github.cellul4r.max_flow_racer.account.application.ChangePasswordUseCase;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.AccountDetails;
import io.github.cellul4r.max_flow_racer.account.domain.LoginLifetime;
import io.github.cellul4r.max_flow_racer.account.presentation.dto.ChangePasswordRequest;
import io.github.cellul4r.max_flow_racer.account.presentation.dto.LoginResponse;
import io.github.cellul4r.max_flow_racer.shared.presentation.AccountId;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * HTTP adapter for changing the password. The use case checks both passwords
 * and ends every login of the account; this browser then gets a new one from
 * {@link LoginSession}. Errors are mapped by {@link AccountExceptionHandler}.
 */
@Tag(name = AccountApi.TAG, description = AccountApi.TAG_DESCRIPTION)
@RestController
public class PasswordController {
    private final ChangePasswordUseCase changePasswordUseCase;
    private final LoginSession loginSession;
    private final Clock clock;

    public PasswordController(ChangePasswordUseCase changePasswordUseCase, LoginSession loginSession, Clock clock) {
        if (changePasswordUseCase == null || loginSession == null || clock == null) {
            throw new IllegalArgumentException("Password controller dependencies must not be null");
        }
        this.changePasswordUseCase = changePasswordUseCase;
        this.loginSession = loginSession;
        this.clock = clock;
    }

    /** Spring Security lets only a logged-in person through to here; a login's name is the account's ID. */
    @Operation(operationId = "changePassword", description = "Changes the password of whoever is logged in. Every "
            + "login of the account ends, on every device. This browser gets a new one, with a new cookie.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Changed: the account, and when the new login ends",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = LoginResponse.class))),
            @ApiResponse(responseCode = "400", description = "The current password is wrong, or the new one breaks a "
                    + "rule or is the current one, with a sentence under the input",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Nobody is logged in",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "Too many passwords are being checked; try again soon",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PostMapping(path = "/api/accounts/me/password", consumes = "application/json", produces = "application/json")
    public LoginResponse changePassword(@RequestBody ChangePasswordRequest typed, @AccountId long accountId,
            HttpServletRequest request, HttpServletResponse response) {
        Account account = changePasswordUseCase.execute(accountId, typed.currentPassword(), typed.newPassword());
        LoginLifetime newLogin = loginSession.start(account.id(), request, response);
        return LoginResponse.from(new AccountDetails(account, true), newLogin, clock.instant());
    }
}
