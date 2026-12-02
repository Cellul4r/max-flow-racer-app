package io.github.cellul4r.max_flow_racer.gameplay.application.gateway;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;

/** Participant-scoped reads of player attempts; see {@link PlayerAttemptRepository} for the shared contract. */
public interface LoadPlayerAttemptGateway {

    /**
     * Returns empty for both a missing attempt and another participant's
     * attempt, so the caller cannot tell them apart.
     */
    Optional<PlayerAttempt> findByIdAndParticipantId(long attemptId, long participantId);
}
