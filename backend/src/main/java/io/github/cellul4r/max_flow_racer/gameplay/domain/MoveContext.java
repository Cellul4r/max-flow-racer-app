package io.github.cellul4r.max_flow_racer.gameplay.domain;

import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

/**
 * What a structural rule may look at. It deliberately has no player snapshot,
 * so structural rules cannot see capacities and cannot hint at correctness.
 */
record MoveContext(FlowNetwork network, ResidualEdgeIndex edges, ResidualEdgeNames names, AugmentationMove move) {
}
