package io.github.cellul4r.max_flow_racer.gameplay.presentation.dto;

import java.util.UUID;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.ClientActionId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RedoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RestartAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.UndoAugmentation;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/** Undo, Redo, or Restart: each needs only the action ID and the revision the client last saw. */
public record HistoryActionRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull UUID clientActionId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull @PositiveOrZero Long expectedRevision) {

    public UndoAugmentation toUndo() {
        return new UndoAugmentation(new ClientActionId(clientActionId), expectedRevision);
    }

    public RedoAugmentation toRedo() {
        return new RedoAugmentation(new ClientActionId(clientActionId), expectedRevision);
    }

    public RestartAttempt toRestart() {
        return new RestartAttempt(new ClientActionId(clientActionId), expectedRevision);
    }
}
