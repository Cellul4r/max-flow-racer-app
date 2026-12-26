package io.github.cellul4r.max_flow_racer.gameplay.application.gateway;

import java.time.Instant;

/**
 * The round's clock as gameplay sees it: whether a round has started, so a
 * player may see its graph, and whether it still accepts player actions. The
 * server owns the round's start, deadline, and end (FR-042, FR-043); the
 * live-session module implements this port.
 */
public interface ActiveRoundGateway {

    /** True while the round is running at {@code now}, the server time. */
    boolean isOpen(long roundId, Instant now);

    /**
     * True once the round's countdown is over at {@code now}, the server time,
     * whether or not the round has ended since; false for a round that has not
     * started or does not exist.
     */
    boolean hasStarted(long roundId, Instant now);
}
