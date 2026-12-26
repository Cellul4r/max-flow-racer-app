package io.github.cellul4r.max_flow_racer.gameconfiguration.application;

import java.util.List;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.InvalidGameConfigurationException;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.ScheduledRound;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;

/** Editable settings only; graph snapshots and reference answers are supplied by the server. */
public record GameConfigurationCommand(
        String title,
        String description,
        Difficulty difficulty,
        GameMode mode,
        boolean penaltiesEnabled,
        boolean spectatingEnabled,
        List<RoundInput> rounds) {

    public GameConfigurationCommand {
        if (rounds == null || rounds.stream().anyMatch(round -> round == null)) {
            throw new InvalidGameConfigurationException("Rounds must not be null or contain null entries");
        }
        rounds = List.copyOf(rounds);
    }

    /**
     * Converts the settings into the domain value object, which enforces their
     * business rules and throws {@link InvalidGameConfigurationException}.
     */
    public GameSettings toSettings() {
        return new GameSettings(title, description, difficulty, mode, penaltiesEnabled, spectatingEnabled);
    }

    public record RoundInput(int roundNumber, int timeLimitMinutes, ProblemSelection problemSelection)
            implements ScheduledRound {
    }

    public sealed interface ProblemSelection permits PreviewProblem, ExistingProblem {
    }

    public record PreviewProblem(long requestedSeed, String generatorVersion) implements ProblemSelection {
    }

    public record ExistingProblem(long problemId) implements ProblemSelection {
    }
}
