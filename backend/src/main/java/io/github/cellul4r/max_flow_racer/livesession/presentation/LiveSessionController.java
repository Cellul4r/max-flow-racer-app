package io.github.cellul4r.max_flow_racer.livesession.presentation;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import io.github.cellul4r.max_flow_racer.livesession.application.GetGameSessionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.LaunchSessionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.GameSessionResponse;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.LaunchSessionRequest;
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
 * HTTP adapter for a host's live sessions. It only translates requests into
 * use-case calls and results into responses; the rules stay in the use cases.
 * The host comes from the temporary {@value #OWNER_HEADER} header until host
 * authentication (HOST-AUTH) exists; the header is not authentication. Errors
 * are mapped by {@link LiveSessionExceptionHandler}.
 */
@Tag(name = "live-sessions", description = "A host's live sessions")
@RestController
@RequestMapping("/api/sessions")
public class LiveSessionController {

    static final String OWNER_HEADER = "X-Owner-Id";
    private static final String OWNER_DESCRIPTION =
            "Temporary host identifier until host authentication (FR-006) exists. Not authentication.";

    private final LaunchSessionUseCase launchUseCase;
    private final GetGameSessionUseCase getUseCase;

    public LiveSessionController(LaunchSessionUseCase launchUseCase, GetGameSessionUseCase getUseCase) {
        if (launchUseCase == null || getUseCase == null) {
            throw new IllegalArgumentException("Live session use cases must not be null");
        }
        this.launchUseCase = launchUseCase;
        this.getUseCase = getUseCase;
    }

    @Operation(operationId = "launchSession")
    @ApiResponses({
            @ApiResponse(responseCode = "201",
                    description = "The launched session in the lobby, with a frozen copy of the configuration",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GameSessionResponse.class))),
            @ApiResponse(responseCode = "400", description = "Missing or invalid host or configuration ID",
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
            @Parameter(description = OWNER_DESCRIPTION) @RequestHeader(OWNER_HEADER) long hostId,
            @Valid @RequestBody LaunchSessionRequest request) {
        var launched = GameSessionResponse.from(launchUseCase.execute(hostId, request.configurationId()));
        var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(launched.id()).toUri();
        return ResponseEntity.created(location).body(launched);
    }

    @Operation(operationId = "getGameSession")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The host's session",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GameSessionResponse.class))),
            @ApiResponse(responseCode = "400", description = "Missing or invalid host or session ID",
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
            @Parameter(description = OWNER_DESCRIPTION) @RequestHeader(OWNER_HEADER) long hostId,
            @PathVariable long id) {
        return GameSessionResponse.from(getUseCase.execute(hostId, id));
    }
}
