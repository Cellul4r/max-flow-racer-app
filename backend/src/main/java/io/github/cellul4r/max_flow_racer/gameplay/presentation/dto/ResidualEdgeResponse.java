package io.github.cellul4r.max_flow_racer.gameplay.presentation.dto;

import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualDirection;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;
import io.swagger.v3.oas.annotations.media.Schema;

/** One residual edge on a saved move's path. */
public record ResidualEdgeResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long edge,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ResidualDirection direction) {

    static ResidualEdgeResponse from(ResidualEdgeId id) {
        return new ResidualEdgeResponse(id.edgeId().value(), id.direction());
    }
}
