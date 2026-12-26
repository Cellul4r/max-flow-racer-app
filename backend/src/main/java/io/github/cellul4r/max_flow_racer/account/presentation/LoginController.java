package io.github.cellul4r.max_flow_racer.account.presentation;

import java.security.Principal;
import java.time.Clock;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.github.cellul4r.max_flow_racer.account.application.GetAccountUseCase;
import io.github.cellul4r.max_flow_racer.account.application.LogInUseCase;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.LoginLifetime;
import io.github.cellul4r.max_flow_racer.account.presentation.dto.LogInRequest;
import io.github.cellul4r.max_flow_racer.account.presentation.dto.LoginResponse;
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
 * HTTP adapter for logging in and out, and for who is logged in until when.
 * The use case checks the email and the password, and {@link LoginSession}
 * remembers the login; errors are mapped by {@link AccountExceptionHandler}.
 */
@Tag(name = AccountApi.TAG, description = AccountApi.TAG_DESCRIPTION)
@RestController
public class LoginController {
    private final LogInUseCase logInUseCase;
    private final GetAccountUseCase getAccountUseCase;
    private final LoginSession loginSession;
    private final Clock clock;

    public LoginController(LogInUseCase logInUseCase, GetAccountUseCase getAccountUseCase, LoginSession loginSession,
            Clock clock) {
        if (logInUseCase == null || getAccountUseCase == null || loginSession == null || clock == null) {
            throw new IllegalArgumentException("Login controller dependencies must not be null");
        }
        this.logInUseCase = logInUseCase;
        this.getAccountUseCase = getAccountUseCase;
        this.loginSession = loginSession;
        this.clock = clock;
    }

    @Operation(operationId = "logIn", description = "Logs in with an email and a password. The browser keeps the "
            + "login in a cookie that it sends by itself. An earlier login of this browser ends.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Logged in: the account, and when the login ends",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = LoginResponse.class))),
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
    public LoginResponse logIn(@RequestBody LogInRequest typed, HttpServletRequest request,
            HttpServletResponse response) {
        Account account = logInUseCase.execute(typed.email(), typed.password());
        return answer(account, loginSession.start(account.id(), request, response));
    }

    /** Spring Security lets only a logged-in person through to here; a login's name is the account's ID. */
    @Operation(operationId = "getMyAccount", description = "Who is logged in in this browser, and until when.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Logged in: the account, and when the login ends",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = LoginResponse.class))),
            @ApiResponse(responseCode = "401", description = "Nobody is logged in",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @GetMapping(path = "/api/accounts/me", produces = "application/json")
    public LoginResponse getMyAccount(Principal login, HttpServletRequest request) {
        return answer(accountOf(login), loginSession.lifetimeOf(request));
    }

    @Operation(operationId = "extendLogin", description = "Makes this browser's login last 10 hours from its start "
            + "instead of 8. Doing it again changes nothing.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Extended: the account, and the new end",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = LoginResponse.class))),
            @ApiResponse(responseCode = "401", description = "Nobody is logged in",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PostMapping(path = "/api/login/extend", produces = "application/json")
    public LoginResponse extendLogin(Principal login, HttpServletRequest request) {
        return answer(accountOf(login), loginSession.extend(request));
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

    private Account accountOf(Principal login) {
        return getAccountUseCase.execute(Long.parseLong(login.getName()));
    }

    private LoginResponse answer(Account account, LoginLifetime login) {
        return LoginResponse.from(account, login, clock.instant());
    }
}
