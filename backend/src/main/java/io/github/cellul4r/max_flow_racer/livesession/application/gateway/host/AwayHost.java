package io.github.cellul4r.max_flow_racer.livesession.application.gateway.host;

import java.time.Instant;

import io.github.cellul4r.max_flow_racer.livesession.domain.game.HostAbsence;

/**
 * A game whose host is away, and since when (LS-7d). The time tells one
 * absence from the next, so a host who came back and left again counts as a
 * new absence.
 */
public record AwayHost(long gameId, Instant since) {

    public AwayHost {
        if (gameId <= 0 || since == null) {
            throw new IllegalArgumentException("Game ID must be positive and the absence must have a start");
        }
    }

    public HostAbsence absence() {
        return HostAbsence.since(since);
    }
}
