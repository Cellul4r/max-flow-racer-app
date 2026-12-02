package io.github.cellul4r.max_flow_racer.gameplay.application;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.PlayerAttemptRepository;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;

/**
 * Test stand-in for the attempt repository. It keeps the stored revision
 * separately from the attempt object, so a save is accepted only from the
 * revision the attempt was loaded at, like the real conditional write.
 * Unlike a real adapter it hands back the same object on every load, which is
 * fine for one request at a time; {@link #simulateConcurrentSave} stands in for
 * a second request that saved first.
 */
final class InMemoryPlayerAttemptRepository implements PlayerAttemptRepository {
    private record Stored(long participantId, PlayerAttempt attempt, long revision) {
    }

    private final Map<Long, Stored> attempts = new HashMap<>();
    private int loads;
    private int saves;

    void add(long attemptId, long participantId, PlayerAttempt attempt) {
        attempts.put(attemptId, new Stored(participantId, attempt, attempt.revision()));
    }

    void simulateConcurrentSave(long attemptId) {
        Stored stored = attempts.get(attemptId);
        attempts.put(attemptId, new Stored(stored.participantId(), stored.attempt(), stored.revision() + 1));
    }

    long storedRevision(long attemptId) {
        return attempts.get(attemptId).revision();
    }

    int loads() {
        return loads;
    }

    int saves() {
        return saves;
    }

    @Override
    public Optional<PlayerAttempt> findByIdAndParticipantId(long attemptId, long participantId) {
        loads++;
        return Optional.ofNullable(attempts.get(attemptId))
                .filter(stored -> stored.participantId() == participantId)
                .map(Stored::attempt);
    }

    @Override
    public boolean saveIfRevisionMatches(long attemptId, long expectedRevision, PlayerAttempt attempt) {
        Stored stored = attempts.get(attemptId);
        if (stored == null || stored.revision() != expectedRevision) {
            return false;
        }
        attempts.put(attemptId, new Stored(stored.participantId(), attempt, attempt.revision()));
        saves++;
        return true;
    }
}
