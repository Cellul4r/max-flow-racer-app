package io.github.cellul4r.max_flow_racer.gameconfiguration.presentation;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationConflictException;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationNotFoundException;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.InvalidGameConfigurationException;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;

/**
 * Maps game configuration failures to HTTP statuses. It runs before the shared
 * {@code ApiExceptionHandler}, whose catch-all would otherwise answer 500;
 * every other failure still falls through to that handler.
 */
@RestControllerAdvice(assignableTypes = GameConfigurationController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GameConfigurationExceptionHandler {

    @ExceptionHandler(InvalidGameConfigurationException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalid(InvalidGameConfigurationException exception) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new ApiErrorResponse(exception.getMessage()));
    }

    @ExceptionHandler(GameConfigurationNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(GameConfigurationNotFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiErrorResponse(exception.getMessage()));
    }

    /** A stale expected revision: the client must reload instead of overwriting a newer edit. */
    @ExceptionHandler(GameConfigurationConflictException.class)
    public ResponseEntity<ApiErrorResponse> handleConflict(GameConfigurationConflictException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiErrorResponse(exception.getMessage()));
    }
}
