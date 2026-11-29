package io.github.cellul4r.max_flow_racer.gameconfiguration.presentation.dto;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.RoundInput;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public record RoundRequest(
        @NotNull Integer roundNumber,
        @NotNull Integer timeLimitMinutes,
        @NotNull @Valid ProblemSelectionRequest problem) {

    RoundInput toInput() {
        return new RoundInput(roundNumber, timeLimitMinutes, problem.toSelection());
    }
}
