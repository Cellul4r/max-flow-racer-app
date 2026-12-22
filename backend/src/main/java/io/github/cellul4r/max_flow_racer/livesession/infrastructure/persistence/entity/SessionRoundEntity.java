package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity;

import java.time.Instant;

import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundState;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A round frozen into a session, with its times once started and ended. It
 * has its own ID because player attempts reference it.
 */
@Entity
@Table(name = "session_rounds")
public class SessionRoundEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false, updatable = false)
    private GameSessionEntity session;
    @Column(nullable = false, updatable = false)
    private int roundNumber;
    @Column(nullable = false, updatable = false)
    private long problemId;
    @Column(nullable = false, updatable = false)
    private int timeLimitMinutes;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RoundState state;
    // Written when the round starts and ends (V5); NULL while PENDING.
    private Instant countdownStartedAt;
    private Instant startedAt;
    private Instant deadlineAt;
    private Instant endedAt;
    @Enumerated(EnumType.STRING)
    private RoundEndReason endReason;

    protected SessionRoundEntity() {
    }

    SessionRoundEntity(GameSessionEntity session, int roundNumber, long problemId, int timeLimitMinutes,
            RoundState state) {
        this.session = session;
        this.roundNumber = roundNumber;
        this.problemId = problemId;
        this.timeLimitMinutes = timeLimitMinutes;
        this.state = state;
    }

    public long getId() {
        return id;
    }

    public GameSessionEntity getSession() {
        return session;
    }

    public int getRoundNumber() {
        return roundNumber;
    }

    public long getProblemId() {
        return problemId;
    }

    public int getTimeLimitMinutes() {
        return timeLimitMinutes;
    }

    public RoundState getState() {
        return state;
    }

    public Instant getCountdownStartedAt() {
        return countdownStartedAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getDeadlineAt() {
        return deadlineAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    public RoundEndReason getEndReason() {
        return endReason;
    }

    /**
     * Copies the round's progress from the domain: its state, its three start
     * times, and its ending, each NULL until it happens. The frozen number,
     * problem, and time limit never change.
     */
    public void recordProgress(RoundState newState, Instant newCountdownStartedAt, Instant newStartedAt,
            Instant newDeadlineAt, Instant newEndedAt, RoundEndReason newEndReason) {
        this.state = newState;
        this.countdownStartedAt = newCountdownStartedAt;
        this.startedAt = newStartedAt;
        this.deadlineAt = newDeadlineAt;
        this.endedAt = newEndedAt;
        this.endReason = newEndReason;
    }
}
