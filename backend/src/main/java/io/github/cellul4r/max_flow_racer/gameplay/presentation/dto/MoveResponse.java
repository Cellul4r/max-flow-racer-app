package io.github.cellul4r.max_flow_racer.gameplay.presentation.dto;

import java.util.List;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.swagger.v3.oas.annotations.media.Schema;

/** A saved move, exactly as the player made it, in the same shape as the request. */
public record MoveResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ResidualEdgeResponse> path,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int bottleneck,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ResidualCapacityResponse> edits) {

    static MoveResponse from(AugmentationMove move) {
        return new MoveResponse(move.path().stream().map(ResidualEdgeResponse::from).toList(), move.bottleneck(),
                move.edits().stream().map(ResidualCapacityResponse::from).toList());
    }
}
