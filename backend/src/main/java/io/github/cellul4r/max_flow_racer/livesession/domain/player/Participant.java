package io.github.cellul4r.max_flow_racer.livesession.domain.player;

import java.time.Instant;

/**
 * A player's active seat in one session. It never carries the seat token or
 * its digest, so the secret stays in persistence.
 */
public record Participant(long id, long sessionId, Nickname nickname, Avatar avatar, Instant joinedAt) {

    public Participant {
        if (id <= 0) {
            throw new IllegalArgumentException("Participant ID must be positive");
        }
        if (sessionId <= 0) {
            throw new IllegalArgumentException("Session ID must be positive");
        }
        if (nickname == null || avatar == null || joinedAt == null) {
            throw new IllegalArgumentException("Participant values must not be null");
        }
    }

    /** The same seat with another avatar. */
    public Participant withAvatar(Avatar newAvatar) {
        return new Participant(id, sessionId, nickname, newAvatar, joinedAt);
    }
}
