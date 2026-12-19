package io.github.cellul4r.max_flow_racer.gameplay.presentation.dto;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdit;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualDirection;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * The capacity the player typed for one residual edge. Its range is not
 * checked here: the move's own rules answer an out-of-range value with a
 * sentence naming the edge.
 */
public record ResidualEditRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull @Positive Long edge,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull ResidualDirection direction,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull Integer capacity) {

    public ResidualEdit toDomain() {
        return new ResidualEdit(new ResidualEdgeId(new EdgeId(edge), direction), capacity);
    }
}
