package io.github.cellul4r.max_flow_racer.gameplay.domain.validation;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided.IncorrectMoveException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.InvalidMoveException;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

/**
 * Everything a mode checks before a submitted move is accepted. One
 * implementation per mode, chosen once per round, so callers never branch on
 * the mode themselves.
 */
public interface MoveValidation {

    /**
     * Returns normally when the move may be accepted. Throws
     * {@link InvalidMoveException} for a malformed move in any mode, and
     * {@link IncorrectMoveException} for a well-formed but wrong move in modes
     * that judge correctness.
     *
     * @param previous the player's snapshot the move starts from
     */
    void validate(FlowNetwork network, PlayerSnapshot previous, AugmentationMove move);
}
