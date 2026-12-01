package io.github.cellul4r.max_flow_racer.gameplay.domain;

import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

/**
 * Challenge Mode: only the structure is checked. A well-formed move is saved
 * as a draft even when its numbers are wrong, and nothing hints at whether it
 * is right (FR-058, FR-067, FR-075). Correctness is judged with the final answer.
 */
public final class ChallengeMoveValidation implements MoveValidation {
    private final MoveStructureChecker structure;

    public ChallengeMoveValidation(MoveStructureChecker structure) {
        if (structure == null) {
            throw new IllegalArgumentException("Move structure checker must not be null");
        }
        this.structure = structure;
    }

    @Override
    public void validate(FlowNetwork network, PlayerSnapshot previous, AugmentationMove move) {
        if (previous == null) {
            throw new IllegalArgumentException("Previous snapshot must not be null");
        }
        structure.check(network, move);
    }
}
