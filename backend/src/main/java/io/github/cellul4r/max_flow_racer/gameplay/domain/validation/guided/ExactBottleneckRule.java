package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided;

import java.util.List;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

/**
 * The bottleneck must equal the smallest capacity on the path. Too large names
 * the first residual edge that cannot carry it; too small names no edge. The
 * messages repeat only the number the player typed, never the right one.
 */
final class ExactBottleneckRule implements GuidedMoveRule {
    @Override
    public Optional<IncorrectMove> violation(GuidedMoveContext context) {
        List<ResidualEdgeId> path = context.move().path();
        int bottleneck = context.move().bottleneck();
        PlayerSnapshot previous = context.previous();

        Optional<ResidualEdgeId> tooSmallForIt = path.stream()
                .filter(id -> previous.capacityOf(id) < bottleneck)
                .findFirst();
        if (tooSmallForIt.isPresent()) {
            ResidualEdgeId id = tooSmallForIt.get();
            return Optional.of(IncorrectMove.at(MoveStage.BOTTLENECK, id,
                    "Bottleneck " + bottleneck + " is more than " + context.names().describe(id) + " can carry."));
        }
        int smallest = path.stream().mapToInt(previous::capacityOf).min().orElseThrow();
        if (bottleneck < smallest) {
            return Optional.of(new IncorrectMove(MoveStage.BOTTLENECK, Optional.empty(),
                    "Bottleneck " + bottleneck + " is less than the smallest capacity on the path."));
        }
        return Optional.empty();
    }
}
