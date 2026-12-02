package io.github.cellul4r.max_flow_racer.gameplay.application.gateway;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;

/** Saves a changed attempt under optimistic concurrency; see {@link PlayerAttemptRepository}. */
public interface SavePlayerAttemptGateway {

    /**
     * Saves the attempt's new state only if the stored revision still equals
     * {@code expectedRevision}, the revision the attempt was loaded at (FR-111,
     * NFR-016). Returns false and writes nothing when another request saved
     * first.
     */
    boolean saveIfRevisionMatches(long attemptId, long expectedRevision, PlayerAttempt attempt);
}
