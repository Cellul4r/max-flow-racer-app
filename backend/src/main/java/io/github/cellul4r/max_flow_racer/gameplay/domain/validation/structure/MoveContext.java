package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdgeIndex;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdgeNames;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

/**
 * What a structural rule may look at. It deliberately has no player snapshot,
 * so structural rules cannot see capacities and cannot hint at correctness.
 */
record MoveContext(FlowNetwork network, ResidualEdgeIndex edges, ResidualEdgeNames names, AugmentationMove move) {

    /** Builds the edge index and names for this network. */
    static MoveContext of(FlowNetwork network, AugmentationMove move) {
        ResidualEdgeIndex edges = new ResidualEdgeIndex(network);
        return new MoveContext(network, edges, new ResidualEdgeNames(network, edges), move);
    }
}
