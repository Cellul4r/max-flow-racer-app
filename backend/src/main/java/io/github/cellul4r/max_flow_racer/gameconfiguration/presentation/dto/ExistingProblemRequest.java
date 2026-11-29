package io.github.cellul4r.max_flow_racer.gameconfiguration.presentation.dto;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.ExistingProblem;
import jakarta.validation.constraints.NotNull;

/** A problem already saved in the configuration being edited. */
public record ExistingProblemRequest(@NotNull Long problemId) implements ProblemSelectionRequest {

    @Override
    public ExistingProblem toSelection() {
        return new ExistingProblem(problemId);
    }
}
