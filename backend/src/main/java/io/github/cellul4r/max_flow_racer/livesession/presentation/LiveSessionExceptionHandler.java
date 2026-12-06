package io.github.cellul4r.max_flow_racer.livesession.presentation;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import io.github.cellul4r.max_flow_racer.livesession.application.error.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.InvalidSessionRequestException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.JoinCodeUnavailableException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.LaunchConfigurationNotFoundException;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;

/**
 * Maps live-session failures to HTTP statuses. It runs before the shared
 * {@code ApiExceptionHandler}, whose catch-all would otherwise answer 500;
 * every other failure still falls through to that handler.
 */
@RestControllerAdvice(assignableTypes = LiveSessionController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class LiveSessionExceptionHandler {

    @ExceptionHandler(InvalidSessionRequestException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalid(InvalidSessionRequestException exception) {
        return error(HttpStatus.BAD_REQUEST, exception);
    }

    /** Missing and someone else's are answered the same, so IDs can't be probed. */
    @ExceptionHandler({LaunchConfigurationNotFoundException.class, GameSessionNotFoundException.class})
    public ResponseEntity<ApiErrorResponse> handleNotFound(RuntimeException exception) {
        return error(HttpStatus.NOT_FOUND, exception);
    }

    /** Every drawn join code was taken: a temporary condition, so the host may simply retry. */
    @ExceptionHandler(JoinCodeUnavailableException.class)
    public ResponseEntity<ApiErrorResponse> handleNoFreeCode(JoinCodeUnavailableException exception) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, exception);
    }

    private static ResponseEntity<ApiErrorResponse> error(HttpStatus status, RuntimeException exception) {
        return ResponseEntity.status(status).body(new ApiErrorResponse(exception.getMessage()));
    }
}
