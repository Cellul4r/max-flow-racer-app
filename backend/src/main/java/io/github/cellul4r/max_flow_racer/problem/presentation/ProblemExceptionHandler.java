package io.github.cellul4r.max_flow_racer.problem.presentation;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import io.github.cellul4r.max_flow_racer.problem.application.InvalidProblemRequestException;
import io.github.cellul4r.max_flow_racer.problem.application.ProblemNotFoundException;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;

/**
 * Maps saved-problem failures to HTTP statuses. It runs before the shared
 * {@code ApiExceptionHandler}, whose catch-all would otherwise answer 500;
 * every other failure still falls through to that handler.
 */
@RestControllerAdvice(assignableTypes = ProblemController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ProblemExceptionHandler {

    @ExceptionHandler(InvalidProblemRequestException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalid(InvalidProblemRequestException exception) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new ApiErrorResponse(exception.getMessage()));
    }

    /** Missing and someone else's problems look the same, so existence is not revealed. */
    @ExceptionHandler(ProblemNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(ProblemNotFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiErrorResponse(exception.getMessage()));
    }
}
