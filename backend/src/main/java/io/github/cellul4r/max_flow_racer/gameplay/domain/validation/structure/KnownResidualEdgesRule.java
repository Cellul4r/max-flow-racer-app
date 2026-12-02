package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure;

import java.util.Optional;
import java.util.stream.Stream;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdit;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

/** Every residual edge on the path and in the edits must belong to this problem. */
final class KnownResidualEdgesRule implements MoveRule {
    @Override
    public Optional<String> violation(MoveContext context) {
        Stream<ResidualEdgeId> used = Stream.concat(
                context.move().path().stream(),
                context.move().edits().stream().map(ResidualEdit::residualEdge));
        return used.anyMatch(id -> context.edges().find(id).isEmpty())
                ? Optional.of("The move uses an edge that is not part of this problem.")
                : Optional.empty();
    }
}
