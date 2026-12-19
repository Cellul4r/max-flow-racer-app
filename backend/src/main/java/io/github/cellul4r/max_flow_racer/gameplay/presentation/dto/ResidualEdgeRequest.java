package io.github.cellul4r.max_flow_racer.gameplay.presentation.dto;

import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualDirection;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** One residual edge on a move's path: an original edge, and whether it is used forward or backward. */
public record ResidualEdgeRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull @Positive Long edge,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull ResidualDirection direction) {

    public ResidualEdgeId toDomain() {
        return new ResidualEdgeId(new EdgeId(edge), direction);
    }
}
