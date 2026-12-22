package io.github.cellul4r.max_flow_racer.gameplay.presentation.dto;

import java.util.Optional;
import java.util.UUID;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.ClientActionId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.MoveToStep;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

/** "Continue from here": the step to go back or forward to in the move list. */
public record MoveToStepRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull UUID clientActionId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull @PositiveOrZero Long expectedRevision,
        @Schema(description = "The step to continue from; null for Start") @Positive Integer target) {

    public MoveToStep toCommand() {
        return new MoveToStep(new ClientActionId(clientActionId), expectedRevision,
                Optional.ofNullable(target).map(StepId::new));
    }
}
