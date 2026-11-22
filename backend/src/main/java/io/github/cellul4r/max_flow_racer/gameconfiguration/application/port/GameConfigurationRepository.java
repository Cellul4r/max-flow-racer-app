package io.github.cellul4r.max_flow_racer.gameconfiguration.application.port;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GeneratedProblem;

/**
 * Persistence boundary for complete configuration snapshots and immutable
 * problems.
 * Each write must run in one adapter-owned transaction covering the
 * configuration,
 * its rounds, and all new problems, even when these use separate JPA
 * repositories.
 * A failed write or rejected update must leave all participating rows
 * unchanged.
 * Existing problem snapshots must never be modified.
 * The adapter assigns unique positive IDs to new configurations and problems
 * during
 * persistence and returns the saved domain snapshot with those IDs. Failed
 * writes
 * may consume generated IDs and leave gaps. No ID allocation is exposed to
 * callers.
 */
public interface GameConfigurationRepository {

    /**
     * Returns empty for both missing configurations and configurations owned by
     * someone else.
     */
    Optional<GameConfiguration> findByIdAndOwnerId(long id, long ownerId);

    /** Returns only the owner's configurations, in the adapter's defined order. */
    List<GameConfiguration> findAllByOwnerId(long ownerId);

    /**
     * Atomically inserts a new configuration, rounds, and problems and returns the
     * saved
     * snapshot with assigned configuration/problem IDs. Never overwrites an
     * existing
     * configuration. Creation data has revision 0 and only NewProblem selections.
     */
    GameConfiguration create(ConfigurationToSave configuration);

    /**
     * Atomically checks configuration ID, owner ID, and expected revision and
     * commits
     * the replacement configuration, rounds, and new problems only if all match.
     * Assigns IDs only to new problems and preserves retained problem IDs. Returns
     * the
     * saved snapshot on success, or empty on mismatch without writing any rows.
     * Supplied revision and timestamps are preserved; existing problems remain
     * immutable.
     */
    Optional<GameConfiguration> updateIfRevisionMatches(
            long id, long expectedRevision, ConfigurationToSave configuration);

    /**
     * Deletes the owner's configuration and its rounds; returns false for missing
     * or unowned ones.
     */
    boolean deleteByIdAndOwnerId(long id, long ownerId);

    /**
     * Validated application data awaiting persistence; new configuration/problem
     * IDs are absent.
     */
    record ConfigurationToSave(
            long ownerId,
            String title,
            String description,
            Difficulty difficulty,
            GameMode mode,
            boolean penaltiesEnabled,
            boolean spectatingEnabled,
            long revision,
            Instant createdAt,
            Instant updatedAt,
            List<RoundToSave> rounds) {
        public ConfigurationToSave {
            rounds = List.copyOf(rounds);
        }
    }

    /**
     * A complete round whose problem ID is either retained or assigned during
     * persistence.
     */
    record RoundToSave(int roundNumber, int timeLimitMinutes, ProblemToSave problem) {
    }

    sealed interface ProblemToSave permits NewProblem, RetainedProblem {
    }

    /**
     * Complete private server output, including the graph, provenance, and
     * reference data, without an ID. The adapter persists the graph, difficulty,
     * requested seed, generator version, and reference maximum flow; the
     * remaining provenance and reference data are reproducible by regenerating
     * from the requested seed with the same generator version and are not stored.
     */
    record NewProblem(GeneratedProblem problem) implements ProblemToSave {
        public NewProblem {
            if (problem == null) {
                throw new IllegalArgumentException("A new problem requires generated data");
            }
        }
    }

    /**
     * An immutable problem already belonging to the configuration being updated.
     */
    record RetainedProblem(long problemId) implements ProblemToSave {
        public RetainedProblem {
            if (problemId <= 0) {
                throw new IllegalArgumentException("A retained problem requires a positive ID");
            }
        }
    }
}
