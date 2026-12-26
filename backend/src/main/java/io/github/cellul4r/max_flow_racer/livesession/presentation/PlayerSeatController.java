package io.github.cellul4r.max_flow_racer.livesession.presentation;

import java.time.Clock;
import java.util.Optional;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import io.github.cellul4r.max_flow_racer.livesession.application.player.ChangeAvatarUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.player.CheckJoinCodeUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.player.GetPlayerLobbyUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.player.JoinSessionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.player.JoinedSeat;
import io.github.cellul4r.max_flow_racer.livesession.application.player.LeaveLobbyUseCase;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.player.ChangeAvatarRequest;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.player.JoinSessionRequest;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.player.PlayerLobbyResponse;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.player.SeatResponse;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * HTTP adapter for players: checking a PIN, joining, and their own lobby
 * seat. It only translates requests into use-case calls and results into
 * responses; the rules stay in the use cases. A player is identified by the
 * seat cookie ({@link SeatCookie}), which the browser sends by itself, so it
 * is hidden from the OpenAPI contract. Errors are mapped by
 * {@link LiveSessionExceptionHandler}.
 */
@Tag(name = LiveSessionApi.TAG, description = LiveSessionApi.TAG_DESCRIPTION)
@RestController
@RequestMapping("/api")
public class PlayerSeatController {

    private static final String MY_SEAT = "/api/seats/me";

    private final CheckJoinCodeUseCase checkUseCase;
    private final JoinSessionUseCase joinUseCase;
    private final GetPlayerLobbyUseCase lobbyUseCase;
    private final ChangeAvatarUseCase changeAvatarUseCase;
    private final LeaveLobbyUseCase leaveUseCase;
    private final Clock clock;

    public PlayerSeatController(CheckJoinCodeUseCase checkUseCase, JoinSessionUseCase joinUseCase,
            GetPlayerLobbyUseCase lobbyUseCase, ChangeAvatarUseCase changeAvatarUseCase,
            LeaveLobbyUseCase leaveUseCase, Clock clock) {
        if (checkUseCase == null || joinUseCase == null || lobbyUseCase == null || changeAvatarUseCase == null
                || leaveUseCase == null || clock == null) {
            throw new IllegalArgumentException("Player seat use cases and clock must not be null");
        }
        this.clock = clock;
        this.checkUseCase = checkUseCase;
        this.joinUseCase = joinUseCase;
        this.lobbyUseCase = lobbyUseCase;
        this.changeAvatarUseCase = changeAvatarUseCase;
        this.leaveUseCase = leaveUseCase;
    }

    @Operation(operationId = "checkJoinCode",
            description = "Step 1 of joining: whether an unfinished game uses the PIN and still lets players in.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "The game is open; ask for a nickname next"),
            @ApiResponse(responseCode = "400", description = "The PIN is not 6 digits",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "No unfinished game uses the PIN",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "The game has started or is full",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @GetMapping(path = "/join-codes/{joinCode}", produces = "application/json")
    public ResponseEntity<Void> checkJoinCode(
            @Parameter(schema = @Schema(type = "string", pattern = "^[0-9]{6}$", example = "012345"))
            @PathVariable String joinCode) {
        checkUseCase.execute(joinCode);
        return ResponseEntity.noContent().build();
    }

    @Operation(operationId = "joinSession", description = "Step 2 of joining. " + SeatCookie.DESCRIPTION
            + " A new seat sets the seat cookie; a browser already seated in this game gets its seat back.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Joined: the new seat, with the seat cookie set",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = SeatResponse.class))),
            @ApiResponse(responseCode = "200", description = "This browser's existing seat in the game",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = SeatResponse.class))),
            @ApiResponse(responseCode = "400", description = "A missing or unusable PIN or nickname",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "No unfinished game uses the PIN",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "The game has started or is full, or the nickname is taken",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PostMapping(path = "/seats", consumes = "application/json", produces = "application/json")
    public ResponseEntity<SeatResponse> joinSession(@RequestBody JoinSessionRequest request,
            @Parameter(hidden = true) @CookieValue(name = SeatCookie.NAME) Optional<String> seatToken) {
        JoinedSeat joined = joinUseCase.execute(request.joinCode(), request.nickname(), seatToken);
        SeatResponse seat = SeatResponse.from(joined.participant());
        return joined.newToken()
                .map(token -> ResponseEntity
                        .created(ServletUriComponentsBuilder.fromCurrentContextPath().path(MY_SEAT).build().toUri())
                        .header(HttpHeaders.SET_COOKIE, SeatCookie.issue(token).toString())
                        .body(seat))
                .orElseGet(() -> ResponseEntity.ok(seat));
    }

    @Operation(operationId = "getMyLobby", description = SeatCookie.DESCRIPTION)
    @ApiResponses({
            @ApiResponse(responseCode = "200",
                    description = "The game and its rounds, the player's seat, everyone in it, and the server time",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = PlayerLobbyResponse.class))),
            @ApiResponse(responseCode = "401", description = "No seat cookie, or the seat was removed",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @GetMapping(path = "/seats/me", produces = "application/json")
    public PlayerLobbyResponse getMyLobby(
            @Parameter(hidden = true) @CookieValue(name = SeatCookie.NAME) Optional<String> seatToken) {
        return PlayerLobbyResponse.from(lobbyUseCase.execute(seatToken), clock.instant());
    }

    @Operation(operationId = "changeMyAvatar", description = SeatCookie.DESCRIPTION)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The seat with its new avatar",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = SeatResponse.class))),
            @ApiResponse(responseCode = "400", description = "No avatar chosen, or not one of the avatars",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "No seat cookie, or the seat was removed",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "The game has started",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PutMapping(path = "/seats/me/avatar", consumes = "application/json", produces = "application/json")
    public SeatResponse changeMyAvatar(@RequestBody ChangeAvatarRequest request,
            @Parameter(hidden = true) @CookieValue(name = SeatCookie.NAME) Optional<String> seatToken) {
        return SeatResponse.from(changeAvatarUseCase.execute(seatToken, request.avatar()));
    }

    @Operation(operationId = "leaveLobby", description = SeatCookie.DESCRIPTION
            + " Frees the player's place and nickname and deletes the seat cookie. Asking again is fine.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "The player is out, or had no seat to begin with"),
            @ApiResponse(responseCode = "409", description = "The game has started, so the seat stays",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @DeleteMapping(path = "/seats/me", produces = "application/json")
    public ResponseEntity<Void> leaveLobby(
            @Parameter(hidden = true) @CookieValue(name = SeatCookie.NAME) Optional<String> seatToken) {
        leaveUseCase.execute(seatToken);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, SeatCookie.clear().toString())
                .build();
    }
}
