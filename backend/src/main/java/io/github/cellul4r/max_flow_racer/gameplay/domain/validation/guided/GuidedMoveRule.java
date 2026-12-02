package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided;

import java.util.Optional;

/**
 * One Guided Mode correctness check. Separate from the structure package's
 * {@code MoveRule} because it needs the player's snapshot, which structural
 * rules must never see. Same contract: return the problem found or empty, never
 * throw for player input, never change anything. Runs only after the structure
 * check has passed.
 */
interface GuidedMoveRule {
    Optional<IncorrectMove> violation(GuidedMoveContext context);
}
