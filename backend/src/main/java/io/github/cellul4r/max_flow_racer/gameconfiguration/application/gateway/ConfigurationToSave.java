package io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway;

import java.time.Instant;
import java.util.List;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.ScheduledRound;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GeneratedProblem;

/**
 * Validated application data awaiting persistence; new configuration/problem
 * IDs are absent.
 */
public record ConfigurationToSave(
        long ownerId,
        GameSettings settings,
        long revision,
        Instant createdAt,
        Instant updatedAt,
        RoundSchedule<RoundToSave> schedule) {

    public ConfigurationToSave {
        if (schedule == null) {
            throw new IllegalArgumentException("Configuration rounds must not be null");
        }
    }

    /** The scheduled rounds in order, as an unmodifiable list. */
    public List<RoundToSave> rounds() {
        return schedule.rounds();
    }

    /**
     * A complete round whose problem ID is either retained or assigned during
     * persistence.
     */
    public record RoundToSave(int roundNumber, int timeLimitMinutes, ProblemToSave problem)
            implements ScheduledRound {
    }

    public sealed interface ProblemToSave permits NewProblem, RetainedProblem {
    }

    /**
     * Complete private server output, including the graph, provenance, and
     * reference data, without an ID. The adapter persists the graph, difficulty,
     * requested seed, generator version, and reference maximum flow; the
     * remaining provenance and reference data are reproducible by regenerating
     * from the requested seed with the same generator version and are not stored.
     */
    public record NewProblem(GeneratedProblem problem) implements ProblemToSave {
        public NewProblem {
            if (problem == null) {
                throw new IllegalArgumentException("A new problem requires generated data");
            }
        }
    }

    /**
     * An immutable problem already belonging to the configuration being updated.
     */
    public record RetainedProblem(long problemId) implements ProblemToSave {
        public RetainedProblem {
            if (problemId <= 0) {
                throw new IllegalArgumentException("A retained problem requires a positive ID");
            }
        }
    }
}
