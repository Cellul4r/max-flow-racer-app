package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided;

import java.util.Optional;

/** Every residual edge on the path must still have capacity in the player's snapshot. */
final class PositiveCapacityPathRule implements GuidedMoveRule {
    @Override
    public Optional<IncorrectMove> violation(GuidedMoveContext context) {
        return context.move().path().stream()
                .filter(id -> context.previous().capacityOf(id) <= 0)
                .findFirst()
                .map(id -> IncorrectMove.at(MoveStage.PATH, id,
                        context.names().describe(id) + " has no capacity left, so it cannot be on the path."));
    }
}
