package io.github.cellul4r.max_flow_racer.livesession.presentation;

import java.util.Optional;

import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.cellul4r.max_flow_racer.livesession.application.results.GetGameResultsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.results.GetRoundResultsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.results.GetScoreboardUseCase;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.results.GameResultsResponse;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.results.RoundResultsResponse;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.results.ScoreboardResponse;
import io.github.cellul4r.max_flow_racer.shared.presentation.AccountId;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * HTTP adapter for the results: each ended round's results (FR-046), the
 * game's standings, which are its final results once it has finished (FR-047,
 * FR-082), and the host's live board of a running round (FR-081, LS-6d). The host reads them with the temporary host header until
 * HOST-AUTH, and players with their seat cookie; both see the same full
 * table. Errors are mapped by {@link LiveSessionExceptionHandler}.
 */
@Tag(name = LiveSessionApi.TAG, description = LiveSessionApi.TAG_DESCRIPTION)
@RestController
@RequestMapping("/api")
public class GameResultsController {

    private static final String ROUND_RESULTS = "Every player of the game, best first, with their status, points, "
            + "time taken, and wrong final answers. A player who never acted is listed like any unfinished player.";
    private static final String GAME_RESULTS = "Every player's points in each ended round and their total, best "
            + "first. Before any round has ended, everyone has 0. Once the game has finished, these are its final "
            + "results.";
    private static final String SCOREBOARD = "The host's live board of a started round, the same as the "
            + "SCOREBOARD_CHANGED event, for a page reload: finishers scored and ranked, players still solving as "
            + "RACING, and the game's totals counting this round's points. An ended round's board is its results.";

    private final GetRoundResultsUseCase roundResults;
    private final GetGameResultsUseCase gameResults;
    private final GetScoreboardUseCase scoreboards;

    public GameResultsController(GetRoundResultsUseCase roundResults, GetGameResultsUseCase gameResults,
            GetScoreboardUseCase scoreboards) {
        if (roundResults == null || gameResults == null || scoreboards == null) {
            throw new IllegalArgumentException("Results use cases must not be null");
        }
        this.roundResults = roundResults;
        this.gameResults = gameResults;
        this.scoreboards = scoreboards;
    }

    @Operation(operationId = "getScoreboard", description = SCOREBOARD)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The round's live board",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ScoreboardResponse.class))),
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
            @ApiResponse(responseCode = "409", description = "The round has not started",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @GetMapping(path = "/sessions/{sessionId}/rounds/{roundNumber}/scoreboard", produces = "application/json")
    public ScoreboardResponse getScoreboard(
            @AccountId long hostId,
            @PathVariable long sessionId, @PathVariable int roundNumber) {
        return ScoreboardResponse.from(scoreboards.forHost(hostId, sessionId, roundNumber));
    }

    @Operation(operationId = "getRoundResults", description = ROUND_RESULTS)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The round's results",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = RoundResultsResponse.class))),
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
            @ApiResponse(responseCode = "409", description = "The round has not ended",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @GetMapping(path = "/sessions/{sessionId}/rounds/{roundNumber}/results", produces = "application/json")
    public RoundResultsResponse getRoundResults(
            @AccountId long hostId,
            @PathVariable long sessionId, @PathVariable int roundNumber) {
        return RoundResultsResponse.from(roundResults.forHost(hostId, sessionId, roundNumber));
    }

    @Operation(operationId = "getGameResults", description = GAME_RESULTS)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The standings, or the final results",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GameResultsResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid session ID",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Nobody is logged in",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Session missing or hosted by someone else",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @GetMapping(path = "/sessions/{sessionId}/results", produces = "application/json")
    public GameResultsResponse getGameResults(
            @AccountId long hostId,
            @PathVariable long sessionId) {
        return GameResultsResponse.from(gameResults.forHost(hostId, sessionId));
    }

    @Operation(operationId = "getMyRoundResults", description = ROUND_RESULTS + " " + SeatCookie.DESCRIPTION)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The round's results, with the player's own line marked",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = RoundResultsResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid round number",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "No seat cookie, or the seat was removed",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "The game has no such round",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "The round has not ended",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @GetMapping(path = "/seats/me/rounds/{roundNumber}/results", produces = "application/json")
    public RoundResultsResponse getMyRoundResults(@PathVariable int roundNumber,
            @Parameter(hidden = true) @CookieValue(name = SeatCookie.NAME) Optional<String> seatToken) {
        return RoundResultsResponse.from(roundResults.forPlayer(seatToken, roundNumber));
    }

    @Operation(operationId = "getMyGameResults", description = GAME_RESULTS + " " + SeatCookie.DESCRIPTION)
    @ApiResponses({
            @ApiResponse(responseCode = "200",
                    description = "The standings, or the final results, with the player's own line marked",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GameResultsResponse.class))),
            @ApiResponse(responseCode = "401", description = "No seat cookie, or the seat was removed",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @GetMapping(path = "/seats/me/results", produces = "application/json")
    public GameResultsResponse getMyGameResults(
            @Parameter(hidden = true) @CookieValue(name = SeatCookie.NAME) Optional<String> seatToken) {
        return GameResultsResponse.from(gameResults.forPlayer(seatToken));
    }
}
