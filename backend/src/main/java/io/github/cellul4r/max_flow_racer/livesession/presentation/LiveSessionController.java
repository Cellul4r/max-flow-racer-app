package io.github.cellul4r.max_flow_racer.livesession.presentation;

import java.time.Clock;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import io.github.cellul4r.max_flow_racer.livesession.application.game.GetGameSessionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.game.LaunchSessionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.host.EndGameByHostUseCase;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.game.GameSessionResponse;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.game.LaunchSessionRequest;
import io.github.cellul4r.max_flow_racer.shared.presentation.AccountId;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * HTTP adapter for a host's live sessions. It only translates requests into
 * use-case calls and results into responses; the rules stay in the use cases.
 * The host is whoever is logged in. Errors are mapped by
 * {@link LiveSessionExceptionHandler}. Each answer carries the server time it
 * was made at, read from the application's {@link Clock}.
 */
@Tag(name = LiveSessionApi.TAG, description = LiveSessionApi.TAG_DESCRIPTION)
@RestController
@RequestMapping("/api/sessions")
public class LiveSessionController {

    private final LaunchSessionUseCase launchUseCase;
    private final GetGameSessionUseCase getUseCase;
    private final EndGameByHostUseCase endUseCase;
    private final Clock clock;

    public LiveSessionController(LaunchSessionUseCase launchUseCase, GetGameSessionUseCase getUseCase,
            EndGameByHostUseCase endUseCase, Clock clock) {
        if (launchUseCase == null || getUseCase == null || endUseCase == null || clock == null) {
            throw new IllegalArgumentException("Live session use cases and clock must not be null");
        }
        this.launchUseCase = launchUseCase;
        this.getUseCase = getUseCase;
        this.endUseCase = endUseCase;
        this.clock = clock;
    }

    @Operation(operationId = "launchSession")
    @ApiResponses({
            @ApiResponse(responseCode = "201",
                    description = "The launched session in the lobby, with a frozen copy of the configuration",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GameSessionResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid configuration ID",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Nobody is logged in",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Configuration missing or owned by someone else",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "No free join code was found; try again",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PostMapping(consumes = "application/json", produces = "application/json")
    public ResponseEntity<GameSessionResponse> launchSession(
            @AccountId long hostId,
            @Valid @RequestBody LaunchSessionRequest request) {
        var launched = GameSessionResponse.from(launchUseCase.execute(hostId, request.configurationId()),
                clock.instant());
        var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(launched.id()).toUri();
        return ResponseEntity.created(location).body(launched);
    }

    @Operation(operationId = "getGameSession")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The host's session",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GameSessionResponse.class))),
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
    @GetMapping(path = "/{id}", produces = "application/json")
    public GameSessionResponse getGameSession(
            @AccountId long hostId,
            @PathVariable long id) {
        return GameSessionResponse.from(getUseCase.execute(hostId, id), clock.instant());
    }

    @Operation(operationId = "endGame",
            description = "Ends the game for everyone now (FR-101). A running round ends with it: players still "
                    + "solving get 0 points and finishers keep theirs. Results are kept and the join code is free "
                    + "again. If the ended round was the last one, the game is COMPLETED, otherwise ENDED_BY_HOST. "
                    + "A game that has already finished is returned unchanged.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The finished game, with why it ended",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GameSessionResponse.class))),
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
    @PostMapping(path = "/{id}/end", produces = "application/json")
    public GameSessionResponse endGame(
            @AccountId long hostId,
            @PathVariable long id) {
        return GameSessionResponse.from(endUseCase.execute(hostId, id), clock.instant());
    }
}
