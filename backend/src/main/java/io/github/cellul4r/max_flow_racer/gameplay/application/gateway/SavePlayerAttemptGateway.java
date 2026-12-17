package io.github.cellul4r.max_flow_racer.gameplay.application.gateway;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;

/** Saves a changed attempt under optimistic concurrency; see {@link PlayerAttemptRepository}. */
public interface SavePlayerAttemptGateway {

    /**
     * Saves the attempt's new state only if the stored revision still equals
     * {@code expectedRevision}, the revision the attempt was loaded at (FR-111,
     * NFR-016). Expected revision 0 means the attempt was just started and is
     * inserted; it is refused when the player already has an attempt in that
     * round. Returns false and writes nothing when another request saved first.
     * Throws {@code RoundClosedException}, writing nothing, when the round has
     * ended: a save never lands in an ended round (FR-049, FR-112).
     */
    boolean saveIfRevisionMatches(AttemptKey key, long expectedRevision, PlayerAttempt attempt);
}
