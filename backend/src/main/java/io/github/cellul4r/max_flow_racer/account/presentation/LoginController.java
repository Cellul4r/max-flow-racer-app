package io.github.cellul4r.max_flow_racer.account.presentation;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.github.cellul4r.max_flow_racer.account.application.LogInUseCase;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.presentation.dto.AccountResponse;
import io.github.cellul4r.max_flow_racer.account.presentation.dto.LogInRequest;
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
 * HTTP adapter for logging in and out. The use case checks the email and the
 * password, and {@link LoginSession} remembers the login; errors are mapped
 * by {@link AccountExceptionHandler}.
 */
@Tag(name = AccountApi.TAG, description = AccountApi.TAG_DESCRIPTION)
@RestController
public class LoginController {
    private final LogInUseCase logInUseCase;
    private final LoginSession loginSession;

    public LoginController(LogInUseCase logInUseCase, LoginSession loginSession) {
        if (logInUseCase == null || loginSession == null) {
            throw new IllegalArgumentException("Login controller dependencies must not be null");
        }
        this.logInUseCase = logInUseCase;
        this.loginSession = loginSession;
    }

    @Operation(operationId = "logIn", description = "Logs in with an email and a password. The browser keeps the "
            + "login in a cookie that it sends by itself. An earlier login of this browser ends.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Logged in: the account",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = AccountResponse.class))),
            @ApiResponse(responseCode = "400", description = "Not a JSON body with an email and a password",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Wrong email or password; it never says which one",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "Too many people at once; try again soon",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PostMapping(path = "/api/login", consumes = "application/json", produces = "application/json")
    public AccountResponse logIn(@RequestBody LogInRequest typed, HttpServletRequest request,
            HttpServletResponse response) {
        Account account = logInUseCase.execute(typed.email(), typed.password());
        loginSession.start(account.id(), request, response);
        return AccountResponse.from(account);
    }

    @Operation(operationId = "logOut", description = "Ends this browser's login. Logins on other devices go on. "
            + "Without a login it does nothing.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Nobody is logged in here any more", content = @Content),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PostMapping("/api/logout")
    public ResponseEntity<Void> logOut(HttpServletRequest request) {
        loginSession.end(request);
        return ResponseEntity.noContent().build();
    }
}
