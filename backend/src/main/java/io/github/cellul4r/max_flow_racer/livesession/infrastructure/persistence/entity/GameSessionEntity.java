package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundState;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

/**
 * A live session row with its frozen settings. The source configuration is a
 * plain column, not a relation, so loading a session never loads the
 * configuration; the database sets it to NULL when that configuration is
 * deleted.
 */
@Entity
@Table(name = "game_sessions")
public class GameSessionEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;
    @Column(nullable = true, updatable = false)
    private Long sourceConfigurationId;
    @Column(nullable = false, updatable = false)
    private long hostUserId;
    @Column(nullable = false, updatable = false)
    private String joinCode;
    @Column(nullable = false, updatable = false)
    private String title;
    @Column(nullable = true, updatable = false)
    private String description;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Difficulty difficulty;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private GameMode mode;
    @Column(nullable = false, updatable = false)
    private boolean penaltiesEnabled;
    @Column(nullable = false, updatable = false)
    private boolean spectatingEnabled;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SessionState state;
    @Column(nullable = false, updatable = false)
    private Instant launchedAt;
    /** When the game finished: its last round ended or it closed for its host; set exactly when FINISHED (V5). */
    private Instant endedAt;
    /** Why the game finished; set exactly when FINISHED (V6). */
    @Enumerated(EnumType.STRING)
    private GameEndReason endReason;
    /** Since when the host is away: the launch, or their last watcher leaving; NULL while they watch (V6). */
    private Instant hostDisconnectedAt;

    @OneToMany(mappedBy = "session", cascade = CascadeType.ALL)
    @OrderBy("roundNumber")
    private List<SessionRoundEntity> rounds = new ArrayList<>();

    protected GameSessionEntity() {
    }

    public GameSessionEntity(long hostUserId, Long sourceConfigurationId, String joinCode, String title,
            String description, Difficulty difficulty, GameMode mode, boolean penaltiesEnabled,
            boolean spectatingEnabled, SessionState state, Instant launchedAt) {
        this.hostUserId = hostUserId;
        this.sourceConfigurationId = sourceConfigurationId;
        this.joinCode = joinCode;
        this.title = title;
        this.description = description;
        this.difficulty = difficulty;
        this.mode = mode;
        this.penaltiesEnabled = penaltiesEnabled;
        this.spectatingEnabled = spectatingEnabled;
        this.state = state;
        this.launchedAt = launchedAt;
    }

    public void addRound(int roundNumber, long problemId, int timeLimitMinutes, RoundState state) {
        rounds.add(new SessionRoundEntity(this, roundNumber, problemId, timeLimitMinutes, state));
    }

    public long getId() {
        return id;
    }

    public Long getSourceConfigurationId() {
        return sourceConfigurationId;
    }

    public long getHostUserId() {
        return hostUserId;
    }

    public String getJoinCode() {
        return joinCode;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public Difficulty getDifficulty() {
        return difficulty;
    }

    public GameMode getMode() {
        return mode;
    }

    public boolean isPenaltiesEnabled() {
        return penaltiesEnabled;
    }

    public boolean isSpectatingEnabled() {
        return spectatingEnabled;
    }

    public SessionState getState() {
        return state;
    }

    public Instant getLaunchedAt() {
        return launchedAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    public GameEndReason getEndReason() {
        return endReason;
    }

    public Instant getHostDisconnectedAt() {
        return hostDisconnectedAt;
    }

    /**
     * Copies the game's progress from the domain: its state, its end and why
     * once FINISHED, and since when its host has been away.
     */
    public void recordProgress(SessionState newState, Instant newEndedAt, GameEndReason newEndReason,
            Instant newHostDisconnectedAt) {
        this.state = newState;
        this.endedAt = newEndedAt;
        this.endReason = newEndReason;
        this.hostDisconnectedAt = newHostDisconnectedAt;
    }

    /** Read-only view; add rounds through {@link #addRound}. */
    public List<SessionRoundEntity> getRounds() {
        return Collections.unmodifiableList(rounds);
    }
}
