package io.github.cellul4r.max_flow_racer.livesession.application.host;

import java.time.Clock;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.HostPresenceGateway;

/**
 * After a restart no host is watching any game, because who watches is kept
 * in memory (LS-7c, owner decision 2026-12-22). Every unfinished game whose
 * host was present therefore counts its host as away from now, so a host who
 * never comes back still has their game closed after the grace and the
 * suspension (FR-106); their first watch ends the absence as usual. This
 * relies on the one backend instance the architecture runs.
 */
public final class MarkHostsAwayAtStartupUseCase {
    private final HostPresenceGateway presence;
    private final Clock clock;

    public MarkHostsAwayAtStartupUseCase(HostPresenceGateway presence, Clock clock) {
        if (presence == null || clock == null) {
            throw new IllegalArgumentException("Startup dependencies must not be null");
        }
        this.presence = presence;
        this.clock = clock;
    }

    /** Returns how many games now count their host as away. */
    public int execute() {
        return presence.markHostsAwayAt(clock.instant());
    }
}
