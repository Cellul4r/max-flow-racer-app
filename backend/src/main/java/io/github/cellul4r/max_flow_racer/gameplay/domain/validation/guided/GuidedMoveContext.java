package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdgeIndex;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdgeNames;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

/**
 * What a Guided rule may look at: the move, the snapshot it starts from, and
 * the edge names for messages. Independent of the structure package's
 * context, so each validation folder keeps its internals to itself.
 */
record GuidedMoveContext(ResidualEdgeNames names, AugmentationMove move, PlayerSnapshot previous) {

    static GuidedMoveContext of(FlowNetwork network, AugmentationMove move, PlayerSnapshot previous) {
        return new GuidedMoveContext(new ResidualEdgeNames(network, new ResidualEdgeIndex(network)), move, previous);
    }
}
