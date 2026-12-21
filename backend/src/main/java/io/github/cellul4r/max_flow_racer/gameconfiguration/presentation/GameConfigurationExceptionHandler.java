package io.github.cellul4r.max_flow_racer.gameconfiguration.presentation;

import java.util.List;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationConflictException;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationNotFoundException;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.InvalidGameConfigurationException;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.FieldViolation;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Maps game configuration failures to HTTP statuses. It runs before the shared
 * {@code ApiExceptionHandler}, whose catch-all would otherwise answer 500;
 * every other failure still falls through to that handler.
 */
@RestControllerAdvice(assignableTypes = GameConfigurationController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GameConfigurationExceptionHandler {

    /**
     * A rule the host broke names its field, so the editor shows the sentence under that input. An
     * update's body nests the configuration, so there the path starts with {@code configuration.},
     * as bean validation's paths already do. A programming mistake has no field and no errors.
     */
    @ExceptionHandler(InvalidGameConfigurationException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalid(InvalidGameConfigurationException exception,
            HttpServletRequest request) {
        String prefix = HttpMethod.PUT.matches(request.getMethod()) ? "configuration." : "";
        List<FieldViolation> errors = exception.field()
                .map(field -> List.of(new FieldViolation(prefix + field, exception.getMessage())))
                .orElse(List.of());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new ApiErrorResponse(exception.getMessage(), errors));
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
