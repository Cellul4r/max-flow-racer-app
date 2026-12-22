package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import io.github.cellul4r.max_flow_racer.livesession.domain.player.NewParticipant;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Nickname;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.ParticipantEntity;

/**
 * Maps seats between the domain and the entity. The seat token digest goes
 * into the row but never back out: the domain {@link Participant} does not
 * carry it.
 */
final class ParticipantEntityMapper {
    private ParticipantEntityMapper() {
    }

    static ParticipantEntity toEntity(NewParticipant seat, long sessionId) {
        return new ParticipantEntity(sessionId, seat.nickname().value(), seat.avatar(),
                seat.seatTokenDigest().value(), seat.joinedAt());
    }

    /** Uses {@code new Nickname}, not {@code Nickname.of}, so a bad row fails instead of being trimmed. */
    static Participant toDomain(ParticipantEntity entity) {
        return new Participant(entity.getId(), entity.getSessionId(), new Nickname(entity.getNickname()),
                entity.getAvatar(), entity.getJoinedAt());
    }
}
