package io.github.cellul4r.max_flow_racer.gameplay.presentation.dto;

import java.time.Instant;
import java.util.List;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.application.PlayerAttemptView;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.github.cellul4r.max_flow_racer.problem.dto.GenerateProblemPreviewResponse.Graph;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The player's attempt after a reload: the round's graph, in the same shape
 * as problem previews so it is drawn alike, and the player's exact position
 * on it (NFR-009, FR-103).
 */
public record PlayerAttemptResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long revision,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) AttemptStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) GameMode mode,
        @Schema(description = "The current step; null at Start") Integer head,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Graph graph,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ResidualCapacityResponse> snapshot,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<HistoryEntryResponse> history,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int incorrectFinalSubmissions,
        @Schema(description = "When the server accepted the right final answer; null until then, and for a player "
                + "whose round ended first")
        Instant finishedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Whether each incorrect final submission "
                + "costs points in this game; always false in Guided Mode")
        boolean penaltiesEnabled) {

    public static PlayerAttemptResponse from(PlayerAttemptView view) {
        return new PlayerAttemptResponse(view.revision(), view.status(), view.mode(),
                view.head().map(StepId::value).orElse(null), Graph.from(view.network()),
                ResidualCapacityResponse.from(view.snapshot()),
                view.history().stream().map(HistoryEntryResponse::from).toList(),
                view.incorrectFinalSubmissions(), view.finishedAt().orElse(null), view.penaltiesEnabled());
    }
}
