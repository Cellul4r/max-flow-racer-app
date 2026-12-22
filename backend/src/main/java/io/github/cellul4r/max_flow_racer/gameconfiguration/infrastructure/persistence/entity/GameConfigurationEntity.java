package io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence.entity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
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

@Entity
@Table(name = "game_configurations")
public class GameConfigurationEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;
    @Column(nullable = false)
    private long ownerUserId;
    @Column(nullable = false)
    private String title;
    @Column(nullable = true)
    private String description;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Difficulty difficulty;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private GameMode mode;
    @Column(nullable = false)
    private boolean penaltiesEnabled;
    @Column(nullable = false)
    private boolean spectatingEnabled;
    @Column(nullable = false)
    private long revision;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "configuration", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id.roundNumber")
    private List<RoundConfigurationEntity> rounds = new ArrayList<>();

    protected GameConfigurationEntity() {
    }

    public GameConfigurationEntity(long ownerUserId, String title, String description, Difficulty difficulty,
            GameMode mode, boolean penaltiesEnabled, boolean spectatingEnabled, long revision, Instant createdAt,
            Instant updatedAt) {
        this.ownerUserId = ownerUserId;
        this.createdAt = createdAt;
        assignDetails(title, description, difficulty, mode, penaltiesEnabled, spectatingEnabled, revision,
                updatedAt);
    }

    public void addRound(int roundNumber, long problemId, int timeLimitMinutes) {
        rounds.add(new RoundConfigurationEntity(this, roundNumber, problemId, timeLimitMinutes));
    }

    /** Replaces every mutable snapshot field. Owner and creation time never change. */
    public void updateDetails(String title, String description, Difficulty difficulty, GameMode mode,
            boolean penaltiesEnabled, boolean spectatingEnabled, long revision, Instant updatedAt) {
        assignDetails(title, description, difficulty, mode, penaltiesEnabled, spectatingEnabled, revision,
                updatedAt);
    }

    /**
     * Private, so the constructor never calls a method a subclass could
     * override (Hibernate proxies subclass this entity, so it cannot be final).
     */
    private void assignDetails(String title, String description, Difficulty difficulty, GameMode mode,
            boolean penaltiesEnabled, boolean spectatingEnabled, long revision, Instant updatedAt) {
        this.title = title;
        this.description = description;
        this.difficulty = difficulty;
        this.mode = mode;
        this.penaltiesEnabled = penaltiesEnabled;
        this.spectatingEnabled = spectatingEnabled;
        this.revision = revision;
        this.updatedAt = updatedAt;
    }

    /**
     * Makes the rounds match {@code replacement}, matched by round number:
     * kept numbers are updated in place, new numbers are added, and dropped
     * numbers are removed (deleted through orphan removal). Rounds are never
     * cleared and re-added: the new round would share its
     * {@code (configuration_id, round_number)} identifier with the removed one
     * still in the persistence context, which Hibernate rejects with
     * {@code EntityExistsException} (and it flushes inserts before deletes).
     */
    public void replaceRounds(List<RoundValues> replacement) {
        if (replacement == null || replacement.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Replacement rounds must not be null");
        }
        Set<Integer> numbers = new HashSet<>();
        for (RoundValues values : replacement) {
            if (!numbers.add(values.roundNumber())) {
                throw new IllegalArgumentException("Duplicate round number: " + values.roundNumber());
            }
        }

        rounds.removeIf(round -> !numbers.contains(round.getRoundNumber()));
        for (RoundValues values : replacement) {
            round(values.roundNumber()).ifPresentOrElse(
                    round -> round.update(values.problemId(), values.timeLimitMinutes()),
                    () -> addRound(values.roundNumber(), values.problemId(), values.timeLimitMinutes()));
        }
    }

    private Optional<RoundConfigurationEntity> round(int roundNumber) {
        return rounds.stream().filter(round -> round.getRoundNumber() == roundNumber).findFirst();
    }

    public long getId() {
        return id;
    }

    public long getOwnerUserId() {
        return ownerUserId;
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

    public long getRevision() {
        return revision;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /** Read-only view; change rounds through {@link #addRound} or {@link #replaceRounds}. */
    public List<RoundConfigurationEntity> getRounds() {
        return Collections.unmodifiableList(rounds);
    }

    public record RoundValues(int roundNumber, long problemId, int timeLimitMinutes) {
    }
}
