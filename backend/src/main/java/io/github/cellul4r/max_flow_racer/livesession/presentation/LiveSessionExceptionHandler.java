package io.github.cellul4r.max_flow_racer.livesession.presentation;

import java.util.List;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import io.github.cellul4r.max_flow_racer.livesession.application.error.ConflictException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.InvalidInputException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.LiveSessionException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.NotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.SeatRequiredException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.UnavailableException;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.FieldViolation;

/**
 * Maps each live-session error category to one HTTP status. The response
 * carries the error's own sentence for the frontend to show, and the same
 * sentence under the input it is about, when it names one. A new error picks
 * a category and needs no change here; a new controller in this package is
 * covered without being listed.
 *
 * <p>It runs before the shared {@code ApiExceptionHandler}, whose catch-all
 * would otherwise answer 500; every other failure still falls through to it.
 */
@RestControllerAdvice(basePackageClasses = LiveSessionExceptionHandler.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class LiveSessionExceptionHandler {

    /** The request had an input the game can't use, such as a PIN that isn't 6 digits. */
    @ExceptionHandler(InvalidInputException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidInput(InvalidInputException exception) {
        return error(HttpStatus.BAD_REQUEST, exception);
    }

    /** No seat cookie that works: the player has to join first. */
    @ExceptionHandler(SeatRequiredException.class)
    public ResponseEntity<ApiErrorResponse> handleSeatRequired(SeatRequiredException exception) {
        return error(HttpStatus.UNAUTHORIZED, exception);
    }

    /** Missing and someone else's are answered the same, so IDs can't be probed. */
    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(NotFoundException exception) {
        return error(HttpStatus.NOT_FOUND, exception);
    }

    /** Allowed in general, but not in the game's current state. */
    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ApiErrorResponse> handleConflict(ConflictException exception) {
        return error(HttpStatus.CONFLICT, exception);
    }

    /** A temporary condition, so the caller may simply retry. */
    @ExceptionHandler(UnavailableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnavailable(UnavailableException exception) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, exception);
    }

    private static ResponseEntity<ApiErrorResponse> error(HttpStatus status, LiveSessionException exception) {
        List<FieldViolation> errors = exception.field()
                .map(field -> List.of(new FieldViolation(field, exception.getMessage())))
                .orElse(List.of());
        return ResponseEntity.status(status).body(new ApiErrorResponse(exception.getMessage(), errors));
    }
}
