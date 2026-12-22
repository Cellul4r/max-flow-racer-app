package io.github.cellul4r.max_flow_racer.livesession.domain.player;

import java.time.Instant;

/**
 * A player's seat about to be saved, before the database gives it an ID and
 * the session it joined is known. It carries the seat token's digest, never
 * the token itself.
 */
public record NewParticipant(Nickname nickname, Avatar avatar, SeatTokenDigest seatTokenDigest, Instant joinedAt) {

    public NewParticipant {
        if (nickname == null || avatar == null || seatTokenDigest == null || joinedAt == null) {
            throw new IllegalArgumentException("New participant values must not be null");
        }
    }

    /** The seat as saved in the session it joined. */
    public Participant withIds(long id, long sessionId) {
        return new Participant(id, sessionId, nickname, avatar, joinedAt);
    }
}
