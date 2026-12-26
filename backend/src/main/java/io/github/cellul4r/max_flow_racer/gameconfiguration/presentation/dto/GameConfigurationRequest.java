package io.github.cellul4r.max_flow_racer.gameconfiguration.presentation.dto;

import java.util.List;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * The editable settings of a configuration as sent over HTTP. Bean validation
 * checks only that required values are present; business rules such as title
 * content, round count, and time limits are enforced by the use case.
 */
public record GameConfigurationRequest(
        @NotNull String title,
        String description,
        @NotNull Difficulty difficulty,
        @NotNull GameMode mode,
        @NotNull Boolean penaltiesEnabled,
        @NotNull Boolean spectatingEnabled,
        @NotNull List<@NotNull @Valid RoundRequest> rounds) {

    /** Call only after bean validation has accepted the request. */
    public GameConfigurationCommand toCommand() {
        return new GameConfigurationCommand(title, description, difficulty, mode, penaltiesEnabled,
                spectatingEnabled, rounds.stream().map(RoundRequest::toInput).toList());
    }
}
