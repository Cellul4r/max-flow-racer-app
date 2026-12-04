package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity;

import io.github.cellul4r.max_flow_racer.livesession.domain.RoundState;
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

/** A round frozen into a session. It has its own ID because player attempts will reference it. */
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
}
