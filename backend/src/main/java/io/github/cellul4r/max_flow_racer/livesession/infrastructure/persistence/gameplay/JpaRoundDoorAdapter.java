package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.gameplay;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundDoorGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundState;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.SessionRoundJpaRepository;

/**
 * Implements gameplay's round door with a shared lock on the round's row
 * (PostgreSQL: {@code SELECT ... FOR SHARE}), held until the attempt save
 * that asked commits. Shared locks do not block each other, so players' saves
 * in one round go through together; ending the round updates the row, which
 * waits for them, and saves arriving afterwards see the round ENDED.
 *
 * <p>Not component-scanned: {@code LiveSessionConfiguration} registers it as
 * the single {@code RoundDoorGateway} bean, like every adapter in this
 * project.
 */
public class JpaRoundDoorAdapter implements RoundDoorGateway {

    private final SessionRoundJpaRepository rounds;

    public JpaRoundDoorAdapter(SessionRoundJpaRepository rounds) {
        if (rounds == null) {
            throw new IllegalArgumentException("Round repository must not be null");
        }
        this.rounds = rounds;
    }

    /** Needs the caller's transaction: on its own, the lock would end as soon as this method returns. */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean enterIfNotEnded(long roundId) {
        return rounds.findSharedLockById(roundId)
                .map(round -> round.getState() != RoundState.ENDED)
                .orElse(false);
    }
}
