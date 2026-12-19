package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import java.util.Optional;

import org.springframework.transaction.annotation.Transactional;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.PlayerRoundGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.SeatToken;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.ParticipantEntity;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.ParticipantJpaRepository;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.SessionRoundJpaRepository;

/**
 * Implements gameplay's seat and round lookup from live-session's tables: the
 * seat is found by its token's digest, as joining stored it, and only while
 * the player has not been removed; a round is found by its number in that
 * player's own game. Plain reads with no lock.
 *
 * <p>Not component-scanned: {@code LiveSessionConfiguration} registers it as
 * the single {@code PlayerRoundGateway} bean, like every adapter in this
 * project.
 */
public class JpaPlayerRoundAdapter implements PlayerRoundGateway {

    private final ParticipantJpaRepository participants;
    private final SessionRoundJpaRepository rounds;

    public JpaPlayerRoundAdapter(ParticipantJpaRepository participants, SessionRoundJpaRepository rounds) {
        if (participants == null || rounds == null) {
            throw new IllegalArgumentException("Participant and round repositories must not be null");
        }
        this.participants = participants;
        this.rounds = rounds;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> findActivePlayer(String seatToken) {
        return digestOf(seatToken)
                .flatMap(participants::findBySeatTokenDigestAndRemovedAtIsNull)
                .map(ParticipantEntity::getId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> findRoundOfPlayer(long participantId, int roundNumber) {
        return rounds.findIdOfPlayersRound(participantId, roundNumber);
    }

    /** The stored form of the token; empty for a malformed one, which can belong to no seat. */
    private static Optional<String> digestOf(String seatToken) {
        try {
            return Optional.of(new SeatToken(seatToken).digest().value());
        } catch (IllegalArgumentException malformed) {
            return Optional.empty();
        }
    }
}
