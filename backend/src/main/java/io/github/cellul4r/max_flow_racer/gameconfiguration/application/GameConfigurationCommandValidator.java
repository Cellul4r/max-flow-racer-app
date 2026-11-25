package io.github.cellul4r.max_flow_racer.gameconfiguration.application;

import java.util.Set;
import java.util.stream.Collectors;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.ExistingProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.PreviewProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.InvalidGameConfigurationException;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundConfiguration;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;

/**
 * Validates a command before any problem is generated or anything is written.
 * Settings rules belong to the {@code GameSettings} value object; this class
 * applies them and checks the round selections. Failures throw
 * {@link InvalidGameConfigurationException}.
 */
public final class GameConfigurationCommandValidator {

    /** A new configuration may only select freshly previewed problems. */
    public void validateForCreate(GameConfigurationCommand command) {
        validate(command, Set.of(), false);
    }

    /**
     * An update may also retain problems already in {@code previous}, but only
     * while the difficulty is unchanged.
     */
    public void validateForUpdate(GameConfigurationCommand command, GameConfiguration previous) {
        Set<Long> existingProblemIds = previous.rounds().stream()
                .map(RoundConfiguration::problemId)
                .collect(Collectors.toSet());
        boolean sameDifficulty = command != null && command.difficulty() == previous.settings().difficulty();
        validate(command, existingProblemIds, sameDifficulty);
    }

    private void validate(GameConfigurationCommand command, Set<Long> existingProblemIds,
            boolean allowExisting) {
        if (command == null) {
            throw new InvalidGameConfigurationException("Game configuration command must not be null");
        }
        command.toSettings(); // GameSettings enforces FR-008 and FR-011 to FR-013
        if (command.rounds().isEmpty() || command.rounds().size() > 3) {
            throw new InvalidGameConfigurationException("Configuration must contain between 1 and 3 rounds");
        }
        for (int index = 0; index < command.rounds().size(); index++) {
            var round = command.rounds().get(index);
            if (round.roundNumber() != index + 1 || round.timeLimitMinutes() <= 0) {
                throw new InvalidGameConfigurationException(
                        "Rounds must be ordered and numbered from 1, with positive time limits in minutes");
            }
            switch (round.problemSelection()) {
                case null -> throw new InvalidGameConfigurationException("Every round requires a problem selection");
                case PreviewProblem preview -> {
                    if (!GraphGenerator.VERSION.equals(preview.generatorVersion())) {
                        throw new InvalidGameConfigurationException("Unsupported problem generator version");
                    }
                }
                case ExistingProblem existing -> {
                    if (!allowExisting || !existingProblemIds.contains(existing.problemId())) {
                        throw new InvalidGameConfigurationException(
                                "Existing problems must belong to this configuration and retain its difficulty");
                    }
                }
            }
        }
    }
}
