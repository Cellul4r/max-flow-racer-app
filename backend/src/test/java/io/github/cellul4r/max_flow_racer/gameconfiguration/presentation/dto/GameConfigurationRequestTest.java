package io.github.cellul4r.max_flow_racer.gameconfiguration.presentation.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.ExistingProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.PreviewProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.RoundInput;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.InvalidGameConfigurationException;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;

/** The request only translates shape into a command; business rules are checked later by the use case. */
class GameConfigurationRequestTest {

    @Test
    void mapsEverySettingAndEachProblemSelectionInRoundOrder() {
        var request = new GameConfigurationRequest("Week 3 quiz", "Practice", Difficulty.HARD, GameMode.CHALLENGE,
                true, false, List.of(
                        new RoundRequest(1, 5, new PreviewProblemRequest("-42", "dag-v1")),
                        new RoundRequest(2, 8, new ExistingProblemRequest(77L))));

        GameConfigurationCommand command = request.toCommand();

        assertEquals(new GameConfigurationCommand("Week 3 quiz", "Practice", Difficulty.HARD, GameMode.CHALLENGE,
                true, false, List.of(
                        new RoundInput(1, 5, new PreviewProblem(-42, "dag-v1")),
                        new RoundInput(2, 8, new ExistingProblem(77)))), command);
    }

    @Test
    void keepsAnAbsentDescriptionAsNull() {
        var request = new GameConfigurationRequest("Game", null, Difficulty.EASY, GameMode.GUIDED, false, true,
                List.of(new RoundRequest(1, 7, new PreviewProblemRequest("1", "dag-v1"))));

        assertNull(request.toCommand().description());
    }

    @ParameterizedTest
    @ValueSource(longs = {Long.MIN_VALUE, -1, 0, Long.MAX_VALUE})
    void parsesEverySigned64BitSeedExactly(long seed) {
        var selection = new PreviewProblemRequest(Long.toString(seed), "dag-v1");

        assertEquals(new PreviewProblem(seed, "dag-v1"), selection.toSelection());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " 1", "1.5", "abc", "0x10", "9223372036854775808", "-9223372036854775809"})
    void rejectsSeedsThatAreNotSigned64BitIntegers(String seed) {
        var selection = new PreviewProblemRequest(seed, "dag-v1");

        var failure = assertThrows(InvalidGameConfigurationException.class, selection::toSelection);
        assertEquals("Requested seed must be a signed 64-bit integer", failure.getMessage());
    }
}
