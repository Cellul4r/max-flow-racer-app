package io.github.cellul4r.max_flow_racer.gameplay.application.gateway;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;

/** Reads one player's attempt in one round; see {@link PlayerAttemptRepository} for the shared contract. */
public interface LoadPlayerAttemptGateway {

    /**
     * The player's attempt in the round, rebuilt from storage; empty when the
     * player has not acted in that round yet, so no attempt has been saved.
     */
    Optional<PlayerAttempt> findByKey(AttemptKey key);
}
