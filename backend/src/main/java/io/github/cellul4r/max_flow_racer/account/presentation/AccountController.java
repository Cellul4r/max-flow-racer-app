package io.github.cellul4r.max_flow_racer.account.presentation;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.cellul4r.max_flow_racer.account.application.RegisterAccountUseCase;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.presentation.dto.AccountResponse;
import io.github.cellul4r.max_flow_racer.account.presentation.dto.RegisterAccountRequest;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * HTTP adapter for accounts. It only translates the request into a use-case
 * call and the result into a response; the rules stay in the use case, and
 * errors are mapped by {@link AccountExceptionHandler}.
 */
@Tag(name = "accounts", description = "Accounts: registering with an email and a password")
@RestController
@RequestMapping("/api/accounts")
public class AccountController {
    private final RegisterAccountUseCase registerUseCase;

    public AccountController(RegisterAccountUseCase registerUseCase) {
        if (registerUseCase == null) {
            throw new IllegalArgumentException("Register account use case must not be null");
        }
        this.registerUseCase = registerUseCase;
    }

    @Operation(operationId = "registerAccount", description = "Creates an account with an email and a password. "
            + "The email is saved in lower case. Registering does not log the person in.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Registered: the account",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = AccountResponse.class))),
            @ApiResponse(responseCode = "400", description = "A wrong email, a wrong password, or both",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "The email already has an account",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "Too many people at once; try again soon",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PostMapping(consumes = "application/json", produces = "application/json")
    public ResponseEntity<AccountResponse> registerAccount(@RequestBody RegisterAccountRequest request) {
        Account account = registerUseCase.execute(request.email(), request.password());
        return ResponseEntity.status(HttpStatus.CREATED).body(AccountResponse.from(account));
    }
}
