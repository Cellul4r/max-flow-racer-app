package io.github.cellul4r.max_flow_racer.gameplay.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.ActiveRoundGateway;

/**
 * Test stand-in for the round clock: started and open until {@link #notStarted()}
 * or {@link #close()}, and it remembers which round was asked about and when.
 */
final class FakeActiveRoundGateway implements ActiveRoundGateway {
    record Question(long roundId, Instant now) {
    }

    private final List<Question> asked = new ArrayList<>();
    private final List<Question> askedIfStarted = new ArrayList<>();
    private boolean open = true;
    private boolean started = true;

    void close() {
        open = false;
    }

    /** The round is still waiting or counting down, so it is neither started nor open. */
    void notStarted() {
        started = false;
        open = false;
    }

    /** The questions asked of {@link #isOpen}. */
    List<Question> asked() {
        return List.copyOf(asked);
    }

    /** The questions asked of {@link #hasStarted}. */
    List<Question> askedIfStarted() {
        return List.copyOf(askedIfStarted);
    }

    @Override
    public boolean isOpen(long roundId, Instant now) {
        asked.add(new Question(roundId, now));
        return open;
    }

    @Override
    public boolean hasStarted(long roundId, Instant now) {
        askedIfStarted.add(new Question(roundId, now));
        return started;
    }
}
