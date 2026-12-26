package io.github.cellul4r.max_flow_racer.gameconfiguration.presentation;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.CreateGameConfigurationUseCase;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.DeleteGameConfigurationUseCase;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GetGameConfigurationUseCase;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.ListGameConfigurationsUseCase;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.UpdateGameConfigurationUseCase;
import io.github.cellul4r.max_flow_racer.gameconfiguration.presentation.dto.GameConfigurationRequest;
import io.github.cellul4r.max_flow_racer.gameconfiguration.presentation.dto.GameConfigurationResponse;
import io.github.cellul4r.max_flow_racer.gameconfiguration.presentation.dto.UpdateGameConfigurationRequest;
import io.github.cellul4r.max_flow_racer.shared.presentation.AccountId;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * HTTP adapter for owner-scoped game configurations. It only translates
 * requests into use-case calls and results into responses: each operation
 * delegates to its own use case, and business rules stay there. The owner is
 * whoever is logged in. Errors are mapped by
 * {@link GameConfigurationExceptionHandler}.
 */
@Tag(name = "game-configurations", description = "A host's saved game configurations")
@RestController
@RequestMapping("/api/game-configurations")
public class GameConfigurationController {

    private final ListGameConfigurationsUseCase listUseCase;
    private final GetGameConfigurationUseCase getUseCase;
    private final CreateGameConfigurationUseCase createUseCase;
    private final UpdateGameConfigurationUseCase updateUseCase;
    private final DeleteGameConfigurationUseCase deleteUseCase;

    public GameConfigurationController(ListGameConfigurationsUseCase listUseCase,
            GetGameConfigurationUseCase getUseCase, CreateGameConfigurationUseCase createUseCase,
            UpdateGameConfigurationUseCase updateUseCase, DeleteGameConfigurationUseCase deleteUseCase) {
        if (listUseCase == null || getUseCase == null || createUseCase == null || updateUseCase == null
                || deleteUseCase == null) {
            throw new IllegalArgumentException("Game configuration use cases must not be null");
        }
        this.listUseCase = listUseCase;
        this.getUseCase = getUseCase;
        this.createUseCase = createUseCase;
        this.updateUseCase = updateUseCase;
        this.deleteUseCase = deleteUseCase;
    }

    @Operation(operationId = "listGameConfigurations")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The owner's game configurations",
                    content = @Content(mediaType = "application/json",
                            array = @ArraySchema(schema = @Schema(implementation = GameConfigurationResponse.class)))),
            @ApiResponse(responseCode = "401", description = "Nobody is logged in",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @GetMapping(produces = "application/json")
    public List<GameConfigurationResponse> listGameConfigurations(
            @AccountId long ownerId) {
        return listUseCase.execute(ownerId).stream().map(GameConfigurationResponse::from).toList();
    }

    @Operation(operationId = "getGameConfiguration")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The game configuration",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GameConfigurationResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid configuration ID",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Nobody is logged in",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Configuration missing or owned by someone else",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @GetMapping(path = "/{id}", produces = "application/json")
    public GameConfigurationResponse getGameConfiguration(
            @AccountId long ownerId,
            @PathVariable long id) {
        return GameConfigurationResponse.from(getUseCase.execute(ownerId, id));
    }

    @Operation(operationId = "createGameConfiguration")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "The created game configuration at revision 0",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GameConfigurationResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request or configuration",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Nobody is logged in",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PostMapping(consumes = "application/json", produces = "application/json")
    public ResponseEntity<GameConfigurationResponse> createGameConfiguration(
            @AccountId long ownerId,
            @Valid @RequestBody GameConfigurationRequest request) {
        var created = GameConfigurationResponse.from(createUseCase.execute(ownerId, request.toCommand()));
        var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(operationId = "updateGameConfiguration")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The updated game configuration at the next revision",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GameConfigurationResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request or configuration",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Nobody is logged in",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Configuration missing or owned by someone else",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Expected revision is stale; reload and retry",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PutMapping(path = "/{id}", consumes = "application/json", produces = "application/json")
    public GameConfigurationResponse updateGameConfiguration(
            @AccountId long ownerId,
            @PathVariable long id,
            @Valid @RequestBody UpdateGameConfigurationRequest request) {
        return GameConfigurationResponse.from(updateUseCase.execute(ownerId, id, request.expectedRevision(),
                request.configuration().toCommand()));
    }

    @Operation(operationId = "deleteGameConfiguration")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Deleted, with its rounds; its problems are kept"),
            @ApiResponse(responseCode = "400", description = "Invalid configuration ID",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Nobody is logged in",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404",
                    description = "Configuration missing, already deleted, or owned by someone else",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteGameConfiguration(
            @AccountId long ownerId,
            @PathVariable long id) {
        deleteUseCase.execute(ownerId, id);
        return ResponseEntity.noContent().build();
    }
}
