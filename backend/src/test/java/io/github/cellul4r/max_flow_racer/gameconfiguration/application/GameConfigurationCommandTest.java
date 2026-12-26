package io.github.cellul4r.max_flow_racer.gameconfiguration.application;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.PreviewProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.RoundInput;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.InvalidGameConfigurationException;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GameConfigurationCommandTest {
    private final RoundInput round = new RoundInput(1, 7, new PreviewProblem(42, GraphGenerator.VERSION));

    @Test
    void takesAnImmutableCopyOfRoundInputs() {
        var rounds = new ArrayList<>(List.of(round));
        var command = command(rounds);
        rounds.clear();

        assertEquals(List.of(round), command.rounds());
        assertThrows(UnsupportedOperationException.class, () -> command.rounds().clear());
    }

    @Test
    void rejectsNullRoundListsAndEntriesAsInvalidCommands() {
        assertThrows(InvalidGameConfigurationException.class, () -> command(null));
        assertThrows(InvalidGameConfigurationException.class, () -> command(Arrays.asList(round, null)));
    }

    private GameConfigurationCommand command(List<RoundInput> rounds) {
        return new GameConfigurationCommand("Game", null, Difficulty.EASY, GameMode.GUIDED, false, false, rounds);
    }
}
