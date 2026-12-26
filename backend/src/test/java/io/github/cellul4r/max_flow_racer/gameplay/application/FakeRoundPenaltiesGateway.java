package io.github.cellul4r.max_flow_racer.gameplay.application;

import java.util.ArrayList;
import java.util.List;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundPenaltiesGateway;

/** Test stand-in for the round's penalties: off until {@link #on()}, and it remembers which rounds were asked about. */
final class FakeRoundPenaltiesGateway implements RoundPenaltiesGateway {
    private final List<Long> asked = new ArrayList<>();
    private boolean penalties;

    void on() {
        penalties = true;
    }

    List<Long> asked() {
        return List.copyOf(asked);
    }

    @Override
    public boolean hasPenalties(long roundId) {
        asked.add(roundId);
        return penalties;
    }
}
