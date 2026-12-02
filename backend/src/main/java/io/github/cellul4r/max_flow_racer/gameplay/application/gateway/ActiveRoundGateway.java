package io.github.cellul4r.max_flow_racer.gameplay.application.gateway;

import java.time.Instant;

/**
 * Whether the round an attempt belongs to still accepts player actions. The
 * server owns the round's start, deadline, and end (FR-042, FR-043); the
 * live-session module implements this port.
 */
public interface ActiveRoundGateway {

    /** True while the attempt's round is running at {@code now}, the server time. */
    boolean isOpen(long attemptId, Instant now);
}
