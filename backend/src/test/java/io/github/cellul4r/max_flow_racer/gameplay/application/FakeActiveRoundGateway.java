package io.github.cellul4r.max_flow_racer.gameplay.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.ActiveRoundGateway;

/** Test stand-in for the round port: open until {@link #close()}, and it remembers which round was asked about and when. */
final class FakeActiveRoundGateway implements ActiveRoundGateway {
    record Question(long roundId, Instant now) {
    }

    private final List<Question> asked = new ArrayList<>();
    private boolean open = true;

    void close() {
        open = false;
    }

    List<Question> asked() {
        return List.copyOf(asked);
    }

    @Override
    public boolean isOpen(long roundId, Instant now) {
        asked.add(new Question(roundId, now));
        return open;
    }
}
