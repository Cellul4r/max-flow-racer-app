package io.github.cellul4r.max_flow_racer.gameplay.presentation.dto;

import java.util.Optional;
import java.util.UUID;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.ClientActionId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * A new move, made from the position the client last saw: its revision and
 * head. A retry sends the same action ID and gets the same reply.
 */
public record SubmitMoveRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull UUID clientActionId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull @PositiveOrZero Long expectedRevision,
        @Schema(description = "The step the move follows; null when it is made from Start") @Positive Integer expectedHead,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull @Valid MoveRequest move) {

    public SubmitAugmentation toCommand() {
        return new SubmitAugmentation(new ClientActionId(clientActionId), expectedRevision,
                Optional.ofNullable(expectedHead).map(StepId::new), move.toDomain());
    }
}
