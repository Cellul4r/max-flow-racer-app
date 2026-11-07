package io.github.cellul4r.max_flow_racer.problem.domain.residual;

import io.github.cellul4r.max_flow_racer.problem.domain.graph.Edge;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

import java.util.ArrayList;
import java.util.List;

public class ResidualNetworkFactory {

    public List<ResidualEdge> createInitialEdges(FlowNetwork network) {
        if (network == null) {
            throw new IllegalArgumentException("Flow network must not be null");
        }

        List<ResidualEdge> residualEdges = new ArrayList<>();
        for (Edge edge : network.edges()) {
            residualEdges.add(new ResidualEdge(
                    new ResidualEdgeId(edge.id(), ResidualDirection.FORWARD),
                    edge.from(), edge.to(), edge.capacity()));
            residualEdges.add(new ResidualEdge(
                    new ResidualEdgeId(edge.id(), ResidualDirection.BACKWARD),
                    edge.to(), edge.from(), 0));
        }

        return List.copyOf(residualEdges);
    }
}
