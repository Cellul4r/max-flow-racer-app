package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.MoveValidation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.MoveStructureChecker;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

/**
 * Guided Mode: the structure first, then mathematical correctness against the
 * player's current snapshot (FR-057, FR-064 to FR-066). A wrong move is
 * rejected with what is wrong and which residual edge, never the correct
 * value; nothing is saved, so the committed state is unchanged.
 *
 * <p>This is the only way to run the Guided checks, so they always run after
 * the structure check they rely on.
 */
public final class GuidedMoveValidation implements MoveValidation {
    private final MoveStructureChecker structure;
    private final GuidedMoveChecker correctness;

    public GuidedMoveValidation(MoveStructureChecker structure) {
        this(structure, new GuidedMoveChecker());
    }

    GuidedMoveValidation(MoveStructureChecker structure, GuidedMoveChecker correctness) {
        if (structure == null || correctness == null) {
            throw new IllegalArgumentException("Move checkers must not be null");
        }
        this.structure = structure;
        this.correctness = correctness;
    }

    @Override
    public void validate(FlowNetwork network, PlayerSnapshot previous, AugmentationMove move) {
        if (previous == null) {
            throw new IllegalArgumentException("Previous snapshot must not be null");
        }
        structure.check(network, move);
        correctness.check(GuidedMoveContext.of(network, move, previous));
    }
}
