package io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.entity;

import java.time.Instant;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * One player's attempt in one round, as read back. It is never saved through
 * JPA: {@code PlayerAttemptJpaRepository} inserts and updates the row with
 * statements that check the stored revision in the same step, so there are no
 * setters. The game, round, and player are plain columns, not relations, so a
 * load reads nothing else.
 */
@Entity
@Table(name = "player_attempts")
public class PlayerAttemptEntity {
    @Id
    private long id;
    @Column(nullable = false, updatable = false)
    private long sessionId;
    @Column(nullable = false, updatable = false)
    private long roundId;
    @Column(nullable = false, updatable = false)
    private long participantId;
    @Column(nullable = false)
    private long attemptRevision;
    private Integer headStepNumber;
    private Integer tailStepNumber;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AttemptStatus status;
    @Column(nullable = false)
    private int incorrectFinalSubmissions;
    private Instant verifiedFinishedAt;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;

    protected PlayerAttemptEntity() {
    }

    public long getId() {
        return id;
    }

    public long getSessionId() {
        return sessionId;
    }

    public long getRoundId() {
        return roundId;
    }

    public long getParticipantId() {
        return participantId;
    }

    public long getAttemptRevision() {
        return attemptRevision;
    }

    public Integer getHeadStepNumber() {
        return headStepNumber;
    }

    public Integer getTailStepNumber() {
        return tailStepNumber;
    }

    public AttemptStatus getStatus() {
        return status;
    }

    public int getIncorrectFinalSubmissions() {
        return incorrectFinalSubmissions;
    }

    public Instant getVerifiedFinishedAt() {
        return verifiedFinishedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
