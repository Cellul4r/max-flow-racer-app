package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import java.time.Instant;

import io.github.cellul4r.max_flow_racer.livesession.domain.game.HostAbsence;

/**
 * HOST_AWAY's data (LS-7d): since when the host is away, and when the game
 * closes at the earliest. A round still running then ends on its own first.
 */
public record HostAway(Instant hostAwaySince, Instant closesAt) {

    static HostAway from(HostAbsence absence) {
        return new HostAway(absence.since().orElseThrow(), absence.closesAt().orElseThrow());
    }
}
