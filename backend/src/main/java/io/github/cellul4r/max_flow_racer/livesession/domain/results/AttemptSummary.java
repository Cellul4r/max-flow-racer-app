package io.github.cellul4r.max_flow_racer.livesession.domain.results;

import java.time.Instant;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;

/**
 * What a round's results need to know about one player's attempt: its status,
 * its wrong final answers (FR-083), and the server time of a verified finish.
 * Only a {@link AttemptStatus#VERIFIED_FINISHED} attempt has a finish time,
 * and it always has one, as in gameplay's {@code AttemptProgress}.
 */
public record AttemptSummary(long participantId, AttemptStatus status, int incorrectFinalSubmissions,
        Optional<Instant> finishedAt) {

    public AttemptSummary {
        if (participantId <= 0) {
            throw new IllegalArgumentException("Participant ID must be positive");
        }
        if (status == null || finishedAt == null) {
            throw new IllegalArgumentException("Status and finish time must not be null");
        }
        if (incorrectFinalSubmissions < 0) {
            throw new IllegalArgumentException("Incorrect final submissions must not be negative");
        }
        if (finishedAt.isPresent() != (status == AttemptStatus.VERIFIED_FINISHED)) {
            throw new IllegalArgumentException("Only a verified finish has a finish time, and it must have one");
        }
    }
}
