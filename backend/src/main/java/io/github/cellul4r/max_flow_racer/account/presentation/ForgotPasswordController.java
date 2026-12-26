package io.github.cellul4r.max_flow_racer.account.presentation;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.github.cellul4r.max_flow_racer.account.application.ChooseNewPasswordUseCase;
import io.github.cellul4r.max_flow_racer.account.application.RequestNewPasswordUseCase;
import io.github.cellul4r.max_flow_racer.account.presentation.dto.ForgotPasswordRequest;
import io.github.cellul4r.max_flow_racer.account.presentation.dto.NewPasswordRequest;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * HTTP adapter for someone who forgot their password: they ask for a link, and
 * choose a new password with it. Nobody is logged in here, so both URLs are
 * open. Errors are mapped by {@link AccountExceptionHandler}.
 */
@Tag(name = AccountApi.TAG, description = AccountApi.TAG_DESCRIPTION)
@RestController
public class ForgotPasswordController {
    private final RequestNewPasswordUseCase requestNewPasswordUseCase;
    private final ChooseNewPasswordUseCase chooseNewPasswordUseCase;

    public ForgotPasswordController(RequestNewPasswordUseCase requestNewPasswordUseCase,
            ChooseNewPasswordUseCase chooseNewPasswordUseCase) {
        if (requestNewPasswordUseCase == null || chooseNewPasswordUseCase == null) {
            throw new IllegalArgumentException("Forgot password controller dependencies must not be null");
        }
        this.requestNewPasswordUseCase = requestNewPasswordUseCase;
        this.chooseNewPasswordUseCase = chooseNewPasswordUseCase;
    }

    @Operation(operationId = "requestNewPassword", description = "Sends a link to choose a new password, if the email "
            + "has an account. The answer is the same when it has none, and after the third link in an hour, when "
            + "no more are sent.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Asked: a link comes if the email has an account"),
            @ApiResponse(responseCode = "400", description = "It can't be an email",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PostMapping(path = "/api/forgot-password", consumes = "application/json")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void requestNewPassword(@RequestBody ForgotPasswordRequest typed) {
        requestNewPasswordUseCase.execute(typed.email());
    }

    @Operation(operationId = "chooseNewPassword", description = "Saves a new password with the link from the email, "
            + "which works once and for one hour. Every login of the account ends, and nobody is logged in "
            + "afterwards.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Saved: log in with the new password"),
            @ApiResponse(responseCode = "400", description = "The password breaks a rule; the link goes on working",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "410", description = "Used, replaced by a newer one, too old, or never existed",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "Too many passwords are being checked; try again soon",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PostMapping(path = "/api/new-password", consumes = "application/json")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void chooseNewPassword(@RequestBody NewPasswordRequest typed) {
        chooseNewPasswordUseCase.execute(typed.token(), typed.newPassword());
    }
}
