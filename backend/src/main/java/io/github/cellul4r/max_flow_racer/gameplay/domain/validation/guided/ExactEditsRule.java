package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdgeNames;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualDirection;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

/**
 * The player's resulting snapshot must equal the previous one with the
 * bottleneck subtracted from each residual edge on the path, added to its
 * opposite residual edge, and nothing else changed. Checked along the path
 * first (each edge, then its opposite), then every other edge in snapshot
 * order. An unedited path edge keeps its old value, so a missing edit is caught
 * too. Messages say which action to take with the player's own bottleneck,
 * never the resulting value.
 */
final class ExactEditsRule implements GuidedMoveRule {
    @Override
    public Optional<IncorrectMove> violation(GuidedMoveContext context) {
        AugmentationMove move = context.move();
        ResidualEdgeNames names = context.names();
        PlayerSnapshot previous = context.previous();
        PlayerSnapshot result = previous.withEdits(move.edits());
        int bottleneck = move.bottleneck();

        Set<ResidualEdgeId> expectedToChange = new HashSet<>();
        for (ResidualEdgeId id : move.path()) {
            ResidualEdgeId opposite = id.opposite();
            expectedToChange.add(id);
            expectedToChange.add(opposite);
            if (result.capacityOf(id) != previous.capacityOf(id) - bottleneck) {
                return Optional.of(IncorrectMove.at(MoveStage.RESIDUALS, id, names.describe(id)
                        + " is on the path: subtract the bottleneck (" + bottleneck + ") from its capacity."));
            }
            if (result.capacityOf(opposite) != previous.capacityOf(opposite) + bottleneck) {
                return Optional.of(IncorrectMove.at(MoveStage.RESIDUALS, opposite, names.describe(opposite)
                        + " is the " + directionWord(opposite) + " edge of a path edge: add the bottleneck ("
                        + bottleneck + ") to its capacity."));
            }
        }
        return previous.capacities().keySet().stream()
                .filter(id -> !expectedToChange.contains(id))
                .filter(id -> result.capacityOf(id) != previous.capacityOf(id))
                .findFirst()
                .map(id -> IncorrectMove.at(MoveStage.RESIDUALS, id,
                        names.describe(id) + " is not on the path: keep its capacity unchanged."));
    }

    private static String directionWord(ResidualEdgeId id) {
        return id.direction() == ResidualDirection.FORWARD ? "forward" : "backward";
    }
}
