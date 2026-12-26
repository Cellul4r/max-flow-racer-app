package io.github.cellul4r.max_flow_racer.account.presentation;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.github.cellul4r.max_flow_racer.account.application.ConfirmEmailUseCase;
import io.github.cellul4r.max_flow_racer.account.application.CorrectEmailUseCase;
import io.github.cellul4r.max_flow_racer.account.application.SendConfirmationUseCase;
import io.github.cellul4r.max_flow_racer.account.presentation.dto.AccountResponse;
import io.github.cellul4r.max_flow_racer.account.presentation.dto.ConfirmEmailRequest;
import io.github.cellul4r.max_flow_racer.account.presentation.dto.CorrectEmailRequest;
import io.github.cellul4r.max_flow_racer.shared.presentation.AccountId;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * HTTP adapter for confirming the email of an account. Opening the link needs
 * no login, because people read their emails on another device; asking for a
 * new link and correcting the email do. Errors are mapped by
 * {@link AccountExceptionHandler}.
 */
@Tag(name = AccountApi.TAG, description = AccountApi.TAG_DESCRIPTION)
@RestController
public class EmailController {
    private final ConfirmEmailUseCase confirmEmailUseCase;
    private final SendConfirmationUseCase sendConfirmationUseCase;
    private final CorrectEmailUseCase correctEmailUseCase;

    public EmailController(ConfirmEmailUseCase confirmEmailUseCase, SendConfirmationUseCase sendConfirmationUseCase,
            CorrectEmailUseCase correctEmailUseCase) {
        if (confirmEmailUseCase == null || sendConfirmationUseCase == null || correctEmailUseCase == null) {
            throw new IllegalArgumentException("Email controller dependencies must not be null");
        }
        this.confirmEmailUseCase = confirmEmailUseCase;
        this.sendConfirmationUseCase = sendConfirmationUseCase;
        this.correctEmailUseCase = correctEmailUseCase;
    }

    @Operation(operationId = "confirmEmail", description = "Confirms an email with the link that was sent to it, which "
            + "works for 24 hours. Doing it twice does no harm. Call it when the person clicks a button and not when "
            + "the page opens, because some mail programs open every link by themselves.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Confirmed"),
            @ApiResponse(responseCode = "400", description = "The request has no readable body",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "410", description = "Used, replaced by a newer one, too old, or never existed",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PostMapping(path = "/api/confirm-email", consumes = "application/json")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirmEmail(@RequestBody ConfirmEmailRequest link) {
        confirmEmailUseCase.execute(link.token());
    }

    @Operation(operationId = "sendConfirmationEmail", description = "Sends whoever is logged in a new link to confirm "
            + "their email. It replaces the older one.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "A new link is on its way"),
            @ApiResponse(responseCode = "401", description = "Nobody is logged in",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "The email is already confirmed",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "429", description = "They already got 3 links in the last hour",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PostMapping("/api/accounts/me/confirmation-email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void sendConfirmationEmail(@AccountId long accountId) {
        sendConfirmationUseCase.execute(accountId);
    }

    @Operation(operationId = "correctEmail", description = "Corrects the mistyped email of whoever is logged in, and "
            + "sends a link to the new one. Only until the email is confirmed.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Corrected: the account",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = AccountResponse.class))),
            @ApiResponse(responseCode = "400", description = "A wrong email or password, with a sentence under it",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Nobody is logged in",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "The email has another account, or is already confirmed",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "429", description = "They already got 3 links in the last hour",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "Too many passwords are being checked; try again soon",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PutMapping(path = "/api/accounts/me/email", consumes = "application/json", produces = "application/json")
    public AccountResponse correctEmail(@RequestBody CorrectEmailRequest typed, @AccountId long accountId) {
        return AccountResponse.from(
                correctEmailUseCase.execute(accountId, typed.email(), typed.currentPassword()));
    }
}
