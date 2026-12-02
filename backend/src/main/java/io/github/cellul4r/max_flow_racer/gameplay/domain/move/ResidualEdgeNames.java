package io.github.cellul4r.max_flow_racer.gameplay.domain.move;

import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdge;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

/**
 * Player-facing names for residual edges: {@code Edge a->b} in the direction
 * the edge points, so a forward edge of 3 -> 5 is {@code Edge 3->5} and its
 * backward edge is {@code Edge 5->3}. The source and sink are written S and T,
 * matching the graph labels the frontend shows; other nodes use their number.
 * Messages never say "reverse".
 */
public final class ResidualEdgeNames {
    private final FlowNetwork network;
    private final ResidualEdgeIndex index;

    public ResidualEdgeNames(FlowNetwork network, ResidualEdgeIndex index) {
        if (network == null || index == null) {
            throw new IllegalArgumentException("Network and residual edge index must not be null");
        }
        this.network = network;
        this.index = index;
    }

    /** Callers check that the edge belongs to the problem first; an unknown edge is a programming error. */
    public String describe(ResidualEdgeId id) {
        ResidualEdge edge = index.find(id)
                .orElseThrow(() -> new IllegalArgumentException("Residual edge is not part of this problem: " + id));
        return "Edge " + node(edge.from()) + "->" + node(edge.to());
    }

    public String node(NodeId node) {
        if (node.equals(network.source())) {
            return "S";
        }
        if (node.equals(network.sink())) {
            return "T";
        }
        return Long.toString(node.value());
    }
}
