package io.github.cellul4r.max_flow_racer.gameconfiguration.presentation.dto;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.PreviewProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.InvalidGameConfigurationException;
import jakarta.validation.constraints.NotNull;

/**
 * A previewed problem the server regenerates from its seed. The seed is a
 * string because JavaScript numbers cannot hold every 64-bit integer.
 */
public record PreviewProblemRequest(@NotNull String requestedSeed, @NotNull String generatorVersion)
        implements ProblemSelectionRequest {

    @Override
    public PreviewProblem toSelection() {
        long seed;
        try {
            seed = Long.parseLong(requestedSeed);
        } catch (NumberFormatException exception) {
            throw new InvalidGameConfigurationException("Requested seed must be a signed 64-bit integer");
        }
        return new PreviewProblem(seed, generatorVersion);
    }
}
