package io.github.cellul4r.max_flow_racer.account.presentation;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import io.github.cellul4r.max_flow_racer.account.application.error.EmailAlreadyUsedException;
import io.github.cellul4r.max_flow_racer.account.application.error.InvalidNewPasswordException;
import io.github.cellul4r.max_flow_racer.account.application.error.InvalidRegistrationException;
import io.github.cellul4r.max_flow_racer.account.application.error.NotLoggedInException;
import io.github.cellul4r.max_flow_racer.account.application.error.PasswordHasherBusyException;
import io.github.cellul4r.max_flow_racer.account.application.error.SamePasswordException;
import io.github.cellul4r.max_flow_racer.account.application.error.WrongCurrentPasswordException;
import io.github.cellul4r.max_flow_racer.account.application.error.WrongLoginException;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.FieldViolation;

/**
 * Maps the account errors to HTTP statuses, each with its sentence, under the
 * input it is about when there is one. It runs before the shared {@code ApiExceptionHandler},
 * whose catch-all would otherwise answer 500; every other failure still
 * falls through to it.
 */
@RestControllerAdvice(basePackageClasses = AccountExceptionHandler.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AccountExceptionHandler {
    private static final String EMAIL = "email";
    private static final String PASSWORD = "password";
    private static final String CURRENT_PASSWORD = "currentPassword";
    private static final String NEW_PASSWORD = "newPassword";

    /** Every wrong input at once, so the person can fix them together. */
    @ExceptionHandler(InvalidRegistrationException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalid(InvalidRegistrationException exception) {
        List<FieldViolation> errors = Stream.of(
                        exception.emailProblem().map(problem -> new FieldViolation(EMAIL, problem.message())),
                        exception.passwordProblem().map(problem -> new FieldViolation(PASSWORD, problem.message())))
                .flatMap(Optional::stream)
                .toList();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiErrorResponse(exception.getMessage(), errors));
    }

    @ExceptionHandler(EmailAlreadyUsedException.class)
    public ResponseEntity<ApiErrorResponse> handleEmailTaken(EmailAlreadyUsedException exception) {
        return underInput(HttpStatus.CONFLICT, EMAIL, exception);
    }

    /** Not 401: the person is logged in, and a page sends whoever gets a 401 to the login page. */
    @ExceptionHandler(WrongCurrentPasswordException.class)
    public ResponseEntity<ApiErrorResponse> handleWrongCurrentPassword(WrongCurrentPasswordException exception) {
        return underInput(HttpStatus.BAD_REQUEST, CURRENT_PASSWORD, exception);
    }

    @ExceptionHandler({InvalidNewPasswordException.class, SamePasswordException.class})
    public ResponseEntity<ApiErrorResponse> handleUnusableNewPassword(RuntimeException exception) {
        return underInput(HttpStatus.BAD_REQUEST, NEW_PASSWORD, exception);
    }

    /** Under no input: a wrong login never says whether the email or the password is wrong. */
    @ExceptionHandler({WrongLoginException.class, NotLoggedInException.class})
    public ResponseEntity<ApiErrorResponse> handleNoLogin(RuntimeException exception) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiErrorResponse(exception.getMessage()));
    }

    /** A temporary condition, so the caller may simply try again. */
    @ExceptionHandler(PasswordHasherBusyException.class)
    public ResponseEntity<ApiErrorResponse> handleBusy(PasswordHasherBusyException exception) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new ApiErrorResponse(exception.getMessage()));
    }

    private static ResponseEntity<ApiErrorResponse> underInput(HttpStatus status, String input,
            RuntimeException exception) {
        return ResponseEntity.status(status).body(new ApiErrorResponse(exception.getMessage(),
                List.of(new FieldViolation(input, exception.getMessage()))));
    }
}
