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
import io.github.cellul4r.max_flow_racer.account.application.error.InvalidRegistrationException;
import io.github.cellul4r.max_flow_racer.account.application.error.NotLoggedInException;
import io.github.cellul4r.max_flow_racer.account.application.error.PasswordHasherBusyException;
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
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiErrorResponse(exception.getMessage(),
                List.of(new FieldViolation(EMAIL, exception.getMessage()))));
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
}
