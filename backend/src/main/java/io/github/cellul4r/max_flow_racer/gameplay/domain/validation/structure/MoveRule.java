package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure;

import java.util.Optional;

/**
 * One check on a submitted move. Contract shared by every rule, so any rule
 * can take another's place in a checker's list: return a player-safe message
 * for the first problem found, or empty; never throw for bad player input;
 * never change anything.
 */
interface MoveRule {
    Optional<String> violation(MoveContext context);
}
