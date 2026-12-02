package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdit;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

/** No residual edge may be edited more than once in one move. */
final class UniqueEditsRule implements MoveRule {
    @Override
    public Optional<String> violation(MoveContext context) {
        Set<ResidualEdgeId> seen = new HashSet<>();
        return context.move().edits().stream()
                .map(ResidualEdit::residualEdge)
                .filter(id -> !seen.add(id))
                .findFirst()
                .map(id -> context.names().describe(id) + " is edited more than once.");
    }
}
