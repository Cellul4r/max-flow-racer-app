package io.github.cellul4r.max_flow_racer.gameplay.presentation.dto;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.HistoryEntry;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One row of the move list: its position, the step "Continue from here"
 * sends, the move, whether it is the current one, and whether it was undone
 * and can be redone. It says nothing about whether the move was right (FR-075).
 */
public record HistoryEntryResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int number,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int step,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) MoveResponse move,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean current,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean undone) {

    static HistoryEntryResponse from(HistoryEntry entry) {
        return new HistoryEntryResponse(entry.number(), entry.step().value(), MoveResponse.from(entry.move()),
                entry.current(), entry.undone());
    }
}
