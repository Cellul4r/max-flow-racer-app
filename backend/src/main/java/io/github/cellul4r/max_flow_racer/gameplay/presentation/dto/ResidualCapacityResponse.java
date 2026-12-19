package io.github.cellul4r.max_flow_racer.gameplay.presentation.dto;

import java.util.List;
import java.util.Map;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdit;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualDirection;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;
import io.swagger.v3.oas.annotations.media.Schema;

/** One residual edge with a capacity: an entry of the player's graph, or a value they typed in a move. */
public record ResidualCapacityResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long edge,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ResidualDirection direction,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int capacity) {

    /** Every residual edge of the snapshot, in the problem's order, with the player's exact values. */
    public static List<ResidualCapacityResponse> from(PlayerSnapshot snapshot) {
        return snapshot.capacities().entrySet().stream().map(ResidualCapacityResponse::from).toList();
    }

    static ResidualCapacityResponse from(ResidualEdit edit) {
        return of(edit.residualEdge(), edit.capacity());
    }

    private static ResidualCapacityResponse from(Map.Entry<ResidualEdgeId, Integer> entry) {
        return of(entry.getKey(), entry.getValue());
    }

    private static ResidualCapacityResponse of(ResidualEdgeId id, int capacity) {
        return new ResidualCapacityResponse(id.edgeId().value(), id.direction(), capacity);
    }
}
