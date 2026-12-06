package io.github.cellul4r.max_flow_racer.gameplay.application;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.AttemptKey;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.PlayerAttemptRepository;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;

/**
 * Test stand-in for the attempt repository, following the same save rules as
 * the real one: at most one attempt per round and player; a save from
 * revision 0 inserts the attempt, and any other save is accepted only from the
 * stored revision. It keeps that revision apart from the attempt object.
 * Unlike a real adapter it hands back the same object on every load, which is
 * fine for one request at a time; {@link #simulateConcurrentSave} stands in for
 * a second request that saved first.
 */
final class InMemoryPlayerAttemptRepository implements PlayerAttemptRepository {
    private record Stored(PlayerAttempt attempt, long revision) {
    }

    private final Map<AttemptKey, Stored> attempts = new HashMap<>();
    private int loads;
    private int saves;

    void add(AttemptKey key, PlayerAttempt attempt) {
        attempts.put(key, new Stored(attempt, attempt.revision()));
    }

    void simulateConcurrentSave(AttemptKey key) {
        Stored stored = attempts.get(key);
        attempts.put(key, new Stored(stored.attempt(), stored.revision() + 1));
    }

    long storedRevision(AttemptKey key) {
        return attempts.get(key).revision();
    }

    Optional<PlayerAttempt> stored(AttemptKey key) {
        return Optional.ofNullable(attempts.get(key)).map(Stored::attempt);
    }

    int loads() {
        return loads;
    }

    int saves() {
        return saves;
    }

    @Override
    public Optional<PlayerAttempt> findByKey(AttemptKey key) {
        loads++;
        return stored(key);
    }

    @Override
    public boolean saveIfRevisionMatches(AttemptKey key, long expectedRevision, PlayerAttempt attempt) {
        Stored stored = attempts.get(key);
        boolean accepted = stored == null ? expectedRevision == 0 : stored.revision() == expectedRevision;
        if (!accepted) {
            return false;
        }
        attempts.put(key, new Stored(attempt, attempt.revision()));
        saves++;
        return true;
    }
}
