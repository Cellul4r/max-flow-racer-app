package io.github.cellul4r.max_flow_racer.gameconfiguration.presentation.dto;

import java.time.Instant;
import java.util.List;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A saved configuration as the host sees it. The owner ID is not exposed, and
 * the optional description is serialized as {@code null} when absent.
 */
public record GameConfigurationResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long revision,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String title,
        String description,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Difficulty difficulty,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) GameMode mode,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean penaltiesEnabled,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean spectatingEnabled,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant updatedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<Round> rounds) {

    public record Round(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int roundNumber,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int timeLimitMinutes,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long problemId) {
    }

    public static GameConfigurationResponse from(GameConfiguration configuration) {
        var settings = configuration.settings();
        return new GameConfigurationResponse(
                configuration.id(),
                configuration.revision(),
                settings.title(),
                settings.description(),
                settings.difficulty(),
                settings.mode(),
                settings.penaltiesEnabled(),
                settings.spectatingEnabled(),
                configuration.createdAt(),
                configuration.updatedAt(),
                configuration.rounds().stream()
                        .map(round -> new Round(round.roundNumber(), round.timeLimitMinutes(), round.problemId()))
                        .toList());
    }
}
