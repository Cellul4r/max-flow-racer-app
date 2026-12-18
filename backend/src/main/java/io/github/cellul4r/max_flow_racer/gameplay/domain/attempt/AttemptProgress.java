package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

import java.time.Instant;
import java.util.Optional;

/**
 * An attempt's own counters as they are saved, for
 * {@link PlayerAttempt#restore}: the revision, the status, the number of wrong
 * final answers (FR-083), and the server time of a verified finish. Only a
 * {@link AttemptStatus#VERIFIED_FINISHED} attempt has a finish time, and it
 * always has one.
 */
public record AttemptProgress(long revision, AttemptStatus status, int incorrectFinalSubmissions,
        Optional<Instant> finishedAt) {

    public AttemptProgress {
        if (status == null || finishedAt == null) {
            throw new IllegalArgumentException("Status and finish time must not be null");
        }
        if (revision < 0 || incorrectFinalSubmissions < 0) {
            throw new IllegalArgumentException("Revision and incorrect final submissions must not be negative");
        }
        if (finishedAt.isPresent() != (status == AttemptStatus.VERIFIED_FINISHED)) {
            throw new IllegalArgumentException("Only a verified finish has a finish time, and it must have one");
        }
    }
}
