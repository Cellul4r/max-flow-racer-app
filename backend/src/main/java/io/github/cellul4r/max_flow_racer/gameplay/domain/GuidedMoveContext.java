package io.github.cellul4r.max_flow_racer.gameplay.domain;

/** What a Guided rule may look at: the structural context plus the snapshot the move starts from. */
record GuidedMoveContext(MoveContext move, PlayerSnapshot previous) {
}
