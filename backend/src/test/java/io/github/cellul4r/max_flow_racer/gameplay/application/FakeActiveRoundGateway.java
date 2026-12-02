package io.github.cellul4r.max_flow_racer.gameplay.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.ActiveRoundGateway;

/** Test stand-in for the round port: open until {@link #close()}, and it remembers when it was asked. */
final class FakeActiveRoundGateway implements ActiveRoundGateway {
    private final List<Instant> askedAt = new ArrayList<>();
    private boolean open = true;

    void close() {
        open = false;
    }

    List<Instant> askedAt() {
        return List.copyOf(askedAt);
    }

    @Override
    public boolean isOpen(long attemptId, Instant now) {
        askedAt.add(now);
        return open;
    }
}
