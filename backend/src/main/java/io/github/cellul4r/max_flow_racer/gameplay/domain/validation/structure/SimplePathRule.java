package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdge;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

/**
 * The path is one connected chain of residual edges from S to T that visits no
 * node twice. Runs after {@link KnownResidualEdgesRule}, so every edge exists.
 */
final class SimplePathRule implements MoveRule {
    @Override
    public Optional<String> violation(MoveContext context) {
        NodeId source = context.network().source();
        NodeId current = source;
        Set<NodeId> visited = new HashSet<>(Set.of(source));
        boolean first = true;
        for (ResidualEdgeId id : context.move().path()) {
            ResidualEdge edge = context.edges().find(id).orElseThrow();
            if (!edge.from().equals(current)) {
                return Optional.of(first
                        ? "The path must start at S."
                        : context.names().describe(id) + " does not continue from "
                                + context.names().node(current) + ".");
            }
            if (!visited.add(edge.to())) {
                return Optional.of("The path visits " + context.names().node(edge.to()) + " more than once.");
            }
            current = edge.to();
            first = false;
        }
        return current.equals(context.network().sink())
                ? Optional.empty()
                : Optional.of("The path must end at T.");
    }
}
