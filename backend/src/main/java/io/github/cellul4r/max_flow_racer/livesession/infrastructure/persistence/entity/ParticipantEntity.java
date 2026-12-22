package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity;

import java.time.Instant;

import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A player's seat in a session's lobby. The session is a plain column, not a
 * relation, so loading a seat never loads the session. There are no setters:
 * the avatar and the removal time change only through the conditional updates
 * in {@code ParticipantJpaRepository}, which check and change in one
 * statement.
 */
@Entity
@Table(name = "participants")
public class ParticipantEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;
    @Column(nullable = false, updatable = false)
    private long sessionId;
    @Column(nullable = false, updatable = false)
    private String nickname;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Avatar avatar;
    @Column(nullable = false, updatable = false)
    private String seatTokenDigest;
    @Column(nullable = false, updatable = false)
    private Instant joinedAt;
    @Column(nullable = true)
    private Instant removedAt;

    protected ParticipantEntity() {
    }

    /** An active seat; it has no removal time until the host removes the player. */
    public ParticipantEntity(long sessionId, String nickname, Avatar avatar, String seatTokenDigest,
            Instant joinedAt) {
        this.sessionId = sessionId;
        this.nickname = nickname;
        this.avatar = avatar;
        this.seatTokenDigest = seatTokenDigest;
        this.joinedAt = joinedAt;
    }

    public long getId() {
        return id;
    }

    public long getSessionId() {
        return sessionId;
    }

    public String getNickname() {
        return nickname;
    }

    public Avatar getAvatar() {
        return avatar;
    }

    public String getSeatTokenDigest() {
        return seatTokenDigest;
    }

    public Instant getJoinedAt() {
        return joinedAt;
    }

    public Instant getRemovedAt() {
        return removedAt;
    }
}
