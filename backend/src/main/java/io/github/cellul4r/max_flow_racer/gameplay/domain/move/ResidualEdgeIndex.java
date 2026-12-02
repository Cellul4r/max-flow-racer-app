package io.github.cellul4r.max_flow_racer.gameplay.domain.move;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdge;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualNetworkFactory;

/**
 * Looks up the forward and backward edges of one problem by ID, so every rule
 * resolves a residual edge's start and end nodes the same way. Built once per
 * network from {@link ResidualNetworkFactory}.
 */
public final class ResidualEdgeIndex {
    private final Map<ResidualEdgeId, ResidualEdge> edges = new LinkedHashMap<>();

    public ResidualEdgeIndex(FlowNetwork network) {
        if (network == null) {
            throw new IllegalArgumentException("Flow network must not be null");
        }
        for (ResidualEdge edge : new ResidualNetworkFactory().createInitialEdges(network)) {
            edges.put(edge.id(), edge);
        }
    }

    /** Empty when the ID is not a forward or backward edge of this problem. */
    public Optional<ResidualEdge> find(ResidualEdgeId id) {
        return Optional.ofNullable(edges.get(id));
    }
}
