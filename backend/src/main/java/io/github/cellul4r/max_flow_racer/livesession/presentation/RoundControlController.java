package io.github.cellul4r.max_flow_racer.livesession.presentation;

import java.time.Clock;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.cellul4r.max_flow_racer.livesession.application.round.EndRoundByHostUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.round.SkipCountdownUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.round.StartRoundUseCase;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.game.GameSessionResponse;
import io.github.cellul4r.max_flow_racer.shared.presentation.AccountId;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * HTTP adapter for the host's round buttons. It only translates requests into
 * use-case calls and results into responses; the rules stay in the domain.
 * Rounds are named by number in the path, so a double click cannot skip one.
 * The host comes from the temporary host header until HOST-AUTH; errors are
 * mapped by {@link LiveSessionExceptionHandler}.
 */
@Tag(name = LiveSessionApi.TAG, description = LiveSessionApi.TAG_DESCRIPTION)
@RestController
@RequestMapping("/api/sessions/{sessionId}/rounds")
public class RoundControlController {

    private final StartRoundUseCase startUseCase;
    private final SkipCountdownUseCase skipCountdownUseCase;
    private final EndRoundByHostUseCase endUseCase;
    private final Clock clock;

    public RoundControlController(StartRoundUseCase startUseCase, SkipCountdownUseCase skipCountdownUseCase,
            EndRoundByHostUseCase endUseCase, Clock clock) {
        if (startUseCase == null || skipCountdownUseCase == null || endUseCase == null || clock == null) {
            throw new IllegalArgumentException("Round control use cases and clock must not be null");
        }
        this.startUseCase = startUseCase;
        this.skipCountdownUseCase = skipCountdownUseCase;
        this.endUseCase = endUseCase;
        this.clock = clock;
    }

    @Operation(operationId = "startRound",
            description = "Starts the next round: a 5-second countdown, then the round runs for its time limit. "
                    + "Once the first round starts, nobody new can join and players can no longer be removed.")
    @ApiResponses({
            @ApiResponse(responseCode = "200",
                    description = "The game in a round, with the round counting down, its times, and the server time",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GameSessionResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid session ID or round number",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Nobody is logged in",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404",
                    description = "Session missing or hosted by someone else, or the game has no such round",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Not the next round, a round is still running, "
                    + "the game has finished, or nobody has joined",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PostMapping(path = "/{roundNumber}/start", produces = "application/json")
    public GameSessionResponse startRound(
            @AccountId long hostId,
            @PathVariable long sessionId, @PathVariable int roundNumber) {
        return GameSessionResponse.from(startUseCase.execute(hostId, sessionId, roundNumber), clock.instant());
    }

    @Operation(operationId = "skipCountdown",
            description = "Starts the round now instead of at the end of its 5-second countdown. It still runs for its "
                    + "whole time limit. If the countdown is already over, nothing changes.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The game with the round started, its times, and the server time",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GameSessionResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid session ID or round number",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Nobody is logged in",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404",
                    description = "Session missing or hosted by someone else, or the game has no such round",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "The round has not been started or has already ended",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PostMapping(path = "/{roundNumber}/skip-countdown", produces = "application/json")
    public GameSessionResponse skipCountdown(
            @AccountId long hostId,
            @PathVariable long sessionId, @PathVariable int roundNumber) {
        return GameSessionResponse.from(skipCountdownUseCase.execute(hostId, sessionId, roundNumber), clock.instant());
    }

    @Operation(operationId = "endRound",
            description = "Ends a running round now, also during its countdown. Players still solving get 0 points "
                    + "and finishers keep theirs; after the deadline, the round counts as timed out. The game then "
                    + "waits for the next round, or is finished after its last round.")
    @ApiResponses({
            @ApiResponse(responseCode = "200",
                    description = "The game with the round ended, its end time and reason, and the server time",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GameSessionResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid session ID or round number",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Nobody is logged in",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404",
                    description = "Session missing or hosted by someone else, or the game has no such round",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "The round has not started or has already ended",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PostMapping(path = "/{roundNumber}/end", produces = "application/json")
    public GameSessionResponse endRound(
            @AccountId long hostId,
            @PathVariable long sessionId, @PathVariable int roundNumber) {
        return GameSessionResponse.from(endUseCase.execute(hostId, sessionId, roundNumber), clock.instant());
    }
}
