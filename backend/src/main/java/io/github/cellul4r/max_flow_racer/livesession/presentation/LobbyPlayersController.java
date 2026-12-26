package io.github.cellul4r.max_flow_racer.livesession.presentation;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.cellul4r.max_flow_racer.livesession.application.player.ListLobbyPlayersUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.player.RemovePlayerUseCase;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.player.HostLobbyPlayerResponse;
import io.github.cellul4r.max_flow_racer.shared.presentation.AccountId;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * HTTP adapter for the host's view of the players in their game's lobby. It
 * only translates requests into use-case calls and results into responses.
 * The host comes from the temporary host header until HOST-AUTH; errors are
 * mapped by {@link LiveSessionExceptionHandler}.
 */
@Tag(name = LiveSessionApi.TAG, description = LiveSessionApi.TAG_DESCRIPTION)
@RestController
@RequestMapping("/api/sessions/{sessionId}/players")
public class LobbyPlayersController {

    private final ListLobbyPlayersUseCase listUseCase;
    private final RemovePlayerUseCase removeUseCase;

    public LobbyPlayersController(ListLobbyPlayersUseCase listUseCase, RemovePlayerUseCase removeUseCase) {
        if (listUseCase == null || removeUseCase == null) {
            throw new IllegalArgumentException("Lobby player use cases must not be null");
        }
        this.listUseCase = listUseCase;
        this.removeUseCase = removeUseCase;
    }

    @Operation(operationId = "listLobbyPlayers")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The game's active players in join order, with whether each is connected",
                    content = @Content(mediaType = "application/json",
                            array = @ArraySchema(schema = @Schema(implementation = HostLobbyPlayerResponse.class)))),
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
    @GetMapping(produces = "application/json")
    public List<HostLobbyPlayerResponse> listLobbyPlayers(
            @AccountId long hostId,
            @PathVariable long sessionId) {
        return listUseCase.execute(hostId, sessionId).stream().map(HostLobbyPlayerResponse::from).toList();
    }

    @Operation(operationId = "removeLobbyPlayer",
            description = "Removes a player before the first round starts. Their seat cookie stops working, and "
                    + "their place and nickname are free again; they may join again as a new player.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "The player was removed"),
            @ApiResponse(responseCode = "400", description = "Invalid session or player ID",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Nobody is logged in",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404",
                    description = "Session missing or hosted by someone else, or the player is not in it",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "The game has started",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @DeleteMapping(path = "/{playerId}", produces = "application/json")
    public ResponseEntity<Void> removeLobbyPlayer(
            @AccountId long hostId,
            @PathVariable long sessionId, @PathVariable long playerId) {
        removeUseCase.execute(hostId, sessionId, playerId);
        return ResponseEntity.noContent().build();
    }
}
