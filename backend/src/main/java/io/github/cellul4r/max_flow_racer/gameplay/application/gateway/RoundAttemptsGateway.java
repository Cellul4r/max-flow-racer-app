package io.github.cellul4r.max_flow_racer.gameplay.application.gateway;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptProgress;

/**
 * The attempts of one round, as ending the round needs them (FR-043 to
 * FR-048): read every player's progress, then close the attempts in one
 * write. The live-session module calls this port inside its end-round
 * transaction, after shutting the round door ({@link RoundDoorGateway}), so
 * no save can slip in between; only gameplay code writes attempts.
 */
public interface RoundAttemptsGateway {

    /**
     * Must run inside the caller's transaction. Each attempt's progress in the
     * round, by participant ID; players who never acted have none.
     */
    Map<Long, AttemptProgress> progressInRound(long roundId);

    /**
     * Must run inside the caller's transaction. Closes the listed attempts in
     * one write: their status and points, at {@code now}. The revision stays,
     * because closing is not a player's action. Throws
     * {@link IllegalStateException}, so the caller's transaction rolls back,
     * when a listed attempt does not exist or was already closed another way.
     */
    void close(long roundId, List<AttemptClosing> closings, Instant now);
}
