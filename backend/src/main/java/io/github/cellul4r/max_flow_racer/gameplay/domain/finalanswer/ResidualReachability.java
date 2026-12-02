package io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdge;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualNetworkFactory;

/**
 * The nodes the source can still reach in a player's snapshot, following
 * forward and backward edges that have capacity left. When the sink is not
 * among them, no augmenting path is left, so the flow is maximum.
 */
final class ResidualReachability {
    private final NodeId source;
    private final List<ResidualEdge> edges;

    ResidualReachability(FlowNetwork network) {
        if (network == null) {
            throw new IllegalArgumentException("Flow network must not be null");
        }
        this.source = network.source();
        this.edges = new ResidualNetworkFactory().createInitialEdges(network);
    }

    Set<NodeId> fromSource(PlayerSnapshot snapshot) {
        if (snapshot == null) {
            throw new IllegalArgumentException("Snapshot must not be null");
        }
        Set<NodeId> reached = new HashSet<>(Set.of(source));
        Deque<NodeId> waiting = new ArrayDeque<>(reached);
        while (!waiting.isEmpty()) {
            NodeId node = waiting.poll();
            for (ResidualEdge edge : edges) {
                if (edge.from().equals(node) && snapshot.capacityOf(edge.id()) > 0 && reached.add(edge.to())) {
                    waiting.add(edge.to());
                }
            }
        }
        return reached;
    }
}
