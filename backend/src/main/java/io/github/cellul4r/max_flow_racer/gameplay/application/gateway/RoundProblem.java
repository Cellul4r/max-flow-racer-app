package io.github.cellul4r.max_flow_racer.gameplay.application.gateway;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

/**
 * What a round gives every attempt in it: the graph the players solve and the
 * mode that checks their moves. An attempt stores neither, so starting one and
 * rebuilding a saved one both need them.
 */
public record RoundProblem(FlowNetwork network, GameMode mode) {

    public RoundProblem {
        if (network == null || mode == null) {
            throw new IllegalArgumentException("Round network and mode must not be null");
        }
    }
}
