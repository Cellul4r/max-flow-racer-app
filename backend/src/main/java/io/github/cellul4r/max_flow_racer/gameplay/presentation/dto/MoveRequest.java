package io.github.cellul4r.max_flow_racer.gameplay.presentation.dto;

import java.util.List;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * One augmentation: the path from S to T, the bottleneck, and the residual
 * capacities the player typed. Only its shape is checked here; whether it is
 * well formed, and in Guided Mode whether it is right, is the move rules' job.
 */
public record MoveRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull List<@Valid @NotNull ResidualEdgeRequest> path,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull Integer bottleneck,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull List<@Valid @NotNull ResidualEditRequest> edits) {

    public AugmentationMove toDomain() {
        return new AugmentationMove(path.stream().map(ResidualEdgeRequest::toDomain).toList(), bottleneck,
                edits.stream().map(ResidualEditRequest::toDomain).toList());
    }
}
