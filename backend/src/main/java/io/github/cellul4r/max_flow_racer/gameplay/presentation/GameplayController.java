package io.github.cellul4r.max_flow_racer.gameplay.presentation;

import java.util.Optional;

import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.cellul4r.max_flow_racer.gameplay.application.FindPlayerRoundUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.GetPlayerAttemptUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.MoveToStepUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.RedoAugmentationUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.RestartAttemptUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.SubmitAugmentationUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.SubmitFinalAnswerUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.UndoAugmentationUseCase;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.AttemptKey;
import io.github.cellul4r.max_flow_racer.gameplay.presentation.dto.AttemptReplyResponse;
import io.github.cellul4r.max_flow_racer.gameplay.presentation.dto.FinalAnswerReplyResponse;
import io.github.cellul4r.max_flow_racer.gameplay.presentation.dto.FinalAnswerRequest;
import io.github.cellul4r.max_flow_racer.gameplay.presentation.dto.HistoryActionRequest;
import io.github.cellul4r.max_flow_racer.gameplay.presentation.dto.MoveToStepRequest;
import io.github.cellul4r.max_flow_racer.gameplay.presentation.dto.PlayerAttemptResponse;
import io.github.cellul4r.max_flow_racer.gameplay.presentation.dto.SubmitMoveRequest;
import io.github.cellul4r.max_flow_racer.shared.presentation.PlayerSeatCookie;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * The player's attempt in one round of their game, named by its number in the
 * URL. Every endpoint first turns the seat cookie and the round number into
 * the player's own attempt (a client never names a participant: NFR-020,
 * NFR-025), then runs the action and answers with the reply. Malformed bodies
 * are refused before that; gameplay errors become statuses in
 * {@link GameplayExceptionHandler}.
 */
@Tag(name = GameplayApi.TAG, description = GameplayApi.TAG_DESCRIPTION)
@RestController
@RequestMapping("/api/seats/me/rounds/{roundNumber}/attempt")
public class GameplayController {
    private static final String JSON = "application/json";
    private static final String ACTION = PlayerSeatCookie.DESCRIPTION + " Send a new clientActionId for each"
            + " action and the same one to retry it; a retry gets the first reply.";

    private final FindPlayerRoundUseCase findPlayerRound;
    private final GetPlayerAttemptUseCase getAttempt;
    private final SubmitAugmentationUseCase submit;
    private final UndoAugmentationUseCase undo;
    private final RedoAugmentationUseCase redo;
    private final MoveToStepUseCase moveToStep;
    private final RestartAttemptUseCase restart;
    private final SubmitFinalAnswerUseCase finalAnswer;

    public GameplayController(FindPlayerRoundUseCase findPlayerRound, GetPlayerAttemptUseCase getAttempt,
            SubmitAugmentationUseCase submit, UndoAugmentationUseCase undo, RedoAugmentationUseCase redo,
            MoveToStepUseCase moveToStep, RestartAttemptUseCase restart, SubmitFinalAnswerUseCase finalAnswer) {
        if (findPlayerRound == null || getAttempt == null || submit == null || undo == null || redo == null
                || moveToStep == null || restart == null || finalAnswer == null) {
            throw new IllegalArgumentException("Gameplay use cases must not be null");
        }
        this.findPlayerRound = findPlayerRound;
        this.getAttempt = getAttempt;
        this.submit = submit;
        this.undo = undo;
        this.redo = redo;
        this.moveToStep = moveToStep;
        this.restart = restart;
        this.finalAnswer = finalAnswer;
    }

    @Operation(operationId = "getMyAttempt", description = PlayerSeatCookie.DESCRIPTION
            + " The round's graph and the player's exact position on it, for a page load or 'Reload to continue'."
            + " Before the player's first action it is the round's starting position.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The graph and the player's position",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = PlayerAttemptResponse.class))),
            @ApiResponse(responseCode = "400", description = "The round number is not positive",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "No seat cookie, or the seat was removed",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "The game has no round with that number",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "The round has not started yet",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @GetMapping(produces = JSON)
    public PlayerAttemptResponse getMyAttempt(@PathVariable int roundNumber,
            @Parameter(hidden = true) @CookieValue(name = PlayerSeatCookie.NAME) Optional<String> seatToken) {
        AttemptKey mine = findPlayerRound.execute(seatToken, roundNumber);
        return PlayerAttemptResponse.from(getAttempt.execute(mine.participantId(), mine.roundId()));
    }

    @Operation(operationId = "submitMyMove", description = ACTION)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The move is saved; the player's new position",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = AttemptReplyResponse.class))),
            @ApiResponse(responseCode = "400", description = "A missing or malformed field, a move that is not"
                    + " well formed, or in Guided Mode a wrong move (its field names the step to fix)",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "No seat cookie, or the seat was removed",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "The game has no round with that number",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "The round is not open, the attempt is finished, or"
                    + " the position changed since the client saw it: reload",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PostMapping(path = "/moves", consumes = JSON, produces = JSON)
    public AttemptReplyResponse submitMyMove(@PathVariable int roundNumber,
            @Valid @RequestBody SubmitMoveRequest request,
            @Parameter(hidden = true) @CookieValue(name = PlayerSeatCookie.NAME) Optional<String> seatToken) {
        AttemptKey mine = findPlayerRound.execute(seatToken, roundNumber);
        return AttemptReplyResponse.from(submit.execute(mine.participantId(), mine.roundId(), request.toCommand()));
    }

    @Operation(operationId = "undoMyMove", description = ACTION)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The last move is undone and can be redone",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = AttemptReplyResponse.class))),
            @ApiResponse(responseCode = "400", description = "A missing or malformed field",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "No seat cookie, or the seat was removed",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "The game has no round with that number",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Nothing to undo, the round is not open, the attempt"
                    + " is finished, or the position changed since the client saw it",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PostMapping(path = "/undo", consumes = JSON, produces = JSON)
    public AttemptReplyResponse undoMyMove(@PathVariable int roundNumber,
            @Valid @RequestBody HistoryActionRequest request,
            @Parameter(hidden = true) @CookieValue(name = PlayerSeatCookie.NAME) Optional<String> seatToken) {
        AttemptKey mine = findPlayerRound.execute(seatToken, roundNumber);
        return AttemptReplyResponse.from(undo.execute(mine.participantId(), mine.roundId(), request.toUndo()));
    }

    @Operation(operationId = "redoMyMove", description = ACTION)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The next undone move is made again",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = AttemptReplyResponse.class))),
            @ApiResponse(responseCode = "400", description = "A missing or malformed field",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "No seat cookie, or the seat was removed",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "The game has no round with that number",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Nothing to redo, the round is not open, the attempt"
                    + " is finished, or the position changed since the client saw it",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PostMapping(path = "/redo", consumes = JSON, produces = JSON)
    public AttemptReplyResponse redoMyMove(@PathVariable int roundNumber,
            @Valid @RequestBody HistoryActionRequest request,
            @Parameter(hidden = true) @CookieValue(name = PlayerSeatCookie.NAME) Optional<String> seatToken) {
        AttemptKey mine = findPlayerRound.execute(seatToken, roundNumber);
        return AttemptReplyResponse.from(redo.execute(mine.participantId(), mine.roundId(), request.toRedo()));
    }

    @Operation(operationId = "moveMyAttemptToStep", description = ACTION)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The player continues from the chosen step",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = AttemptReplyResponse.class))),
            @ApiResponse(responseCode = "400", description = "A missing or malformed field",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "No seat cookie, or the seat was removed",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "The game has no round with that number",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Already at that step or it is not in the move list,"
                    + " the round is not open, the attempt is finished, or the position changed",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PostMapping(path = "/move-to-step", consumes = JSON, produces = JSON)
    public AttemptReplyResponse moveMyAttemptToStep(@PathVariable int roundNumber,
            @Valid @RequestBody MoveToStepRequest request,
            @Parameter(hidden = true) @CookieValue(name = PlayerSeatCookie.NAME) Optional<String> seatToken) {
        AttemptKey mine = findPlayerRound.execute(seatToken, roundNumber);
        return AttemptReplyResponse.from(moveToStep.execute(mine.participantId(), mine.roundId(),
                request.toCommand()));
    }

    @Operation(operationId = "restartMyAttempt", description = ACTION + " Challenge Mode only.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The player starts again from the original graph",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = AttemptReplyResponse.class))),
            @ApiResponse(responseCode = "400", description = "A missing or malformed field",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "No seat cookie, or the seat was removed",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "The game has no round with that number",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Nothing to restart or not Challenge Mode, the round"
                    + " is not open, the attempt is finished, or the position changed",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PostMapping(path = "/restart", consumes = JSON, produces = JSON)
    public AttemptReplyResponse restartMyAttempt(@PathVariable int roundNumber,
            @Valid @RequestBody HistoryActionRequest request,
            @Parameter(hidden = true) @CookieValue(name = PlayerSeatCookie.NAME) Optional<String> seatToken) {
        AttemptKey mine = findPlayerRound.execute(seatToken, roundNumber);
        return AttemptReplyResponse.from(restart.execute(mine.participantId(), mine.roundId(),
                request.toRestart()));
    }

    @Operation(operationId = "submitMyFinalAnswer", description = ACTION
            + " A wrong answer is still accepted and counted: its verdict names the first part that failed.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The verdict: finished, or the first part that failed",
                    content = @Content(mediaType = JSON,
                            schema = @Schema(implementation = FinalAnswerReplyResponse.class))),
            @ApiResponse(responseCode = "400", description = "A missing or malformed field, or a flow, node, or"
                    + " edge outside the problem",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "No seat cookie, or the seat was removed",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "The game has no round with that number",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "The round is not open, the attempt is finished, or"
                    + " the position changed since the client saw it",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PostMapping(path = "/final-answer", consumes = JSON, produces = JSON)
    public FinalAnswerReplyResponse submitMyFinalAnswer(@PathVariable int roundNumber,
            @Valid @RequestBody FinalAnswerRequest request,
            @Parameter(hidden = true) @CookieValue(name = PlayerSeatCookie.NAME) Optional<String> seatToken) {
        AttemptKey mine = findPlayerRound.execute(seatToken, roundNumber);
        return FinalAnswerReplyResponse.from(finalAnswer.execute(mine.participantId(), mine.roundId(),
                request.toCommand()));
    }
}
