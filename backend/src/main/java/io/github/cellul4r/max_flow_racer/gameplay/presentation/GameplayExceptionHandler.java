package io.github.cellul4r.max_flow_racer.gameplay.presentation;

import java.util.List;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import io.github.cellul4r.max_flow_racer.gameplay.application.exception.AttemptNotFoundException;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.InvalidAttemptRequestException;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.NotInGameException;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.RoundClosedException;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.RoundNotStartedException;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.UnknownRoundException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptNotSolvingException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.ClientActionIdReusedException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.StaleAttemptException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.HistoryActionRejectedException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.InvalidFinalAnswerException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided.IncorrectMoveException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.InvalidMoveException;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.FieldViolation;

/**
 * Maps every gameplay error to its status, with the error's own sentence as
 * the message, so none answers 500. It runs before the shared
 * {@code ApiExceptionHandler}, which still answers malformed requests.
 *
 * <ul>
 * <li>400: the request or the move is wrong, and the player can fix it.</li>
 * <li>401: no usable seat.</li>
 * <li>404: no such round, or nothing to play in it.</li>
 * <li>409: the attempt or the round is not in a state that allows the action;
 * reloading or waiting resolves it.</li>
 * </ul>
 */
@RestControllerAdvice(assignableTypes = GameplayController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GameplayExceptionHandler {

    @ExceptionHandler({ InvalidAttemptRequestException.class, InvalidMoveException.class,
            InvalidFinalAnswerException.class })
    public ResponseEntity<ApiErrorResponse> handleInvalid(RuntimeException exception) {
        return error(HttpStatus.BAD_REQUEST, exception);
    }

    /** A wrong Guided move names the editor step to fix, so the client can take the player there. */
    @ExceptionHandler(IncorrectMoveException.class)
    public ResponseEntity<ApiErrorResponse> handleIncorrectMove(IncorrectMoveException exception) {
        String field = switch (exception.incorrectMove().stage()) {
            case PATH -> "move.path";
            case BOTTLENECK -> "move.bottleneck";
            case RESIDUALS -> "move.edits";
        };
        String message = exception.getMessage();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiErrorResponse(message, List.of(new FieldViolation(field, message))));
    }

    @ExceptionHandler(NotInGameException.class)
    public ResponseEntity<ApiErrorResponse> handleNotInGame(NotInGameException exception) {
        return error(HttpStatus.UNAUTHORIZED, exception);
    }

    @ExceptionHandler({ UnknownRoundException.class, AttemptNotFoundException.class })
    public ResponseEntity<ApiErrorResponse> handleNotFound(RuntimeException exception) {
        return error(HttpStatus.NOT_FOUND, exception);
    }

    @ExceptionHandler({ StaleAttemptException.class, ClientActionIdReusedException.class,
            AttemptNotSolvingException.class, HistoryActionRejectedException.class, RoundClosedException.class,
            RoundNotStartedException.class })
    public ResponseEntity<ApiErrorResponse> handleConflict(RuntimeException exception) {
        return error(HttpStatus.CONFLICT, exception);
    }

    private static ResponseEntity<ApiErrorResponse> error(HttpStatus status, RuntimeException exception) {
        return ResponseEntity.status(status).body(new ApiErrorResponse(exception.getMessage()));
    }
}
