package io.github.cellul4r.max_flow_racer.gameconfiguration.domain;

import java.util.function.Consumer;
import java.util.stream.Stream;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.Difficulty;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GameSettingsTest {

    @ParameterizedTest
    @CsvSource({"GUIDED, false, false", "GUIDED, false, true",
            "CHALLENGE, false, false", "CHALLENGE, false, true",
            "CHALLENGE, true, false", "CHALLENGE, true, true"})
    void acceptsSupportedModePenaltyAndSpectatingCombinations(GameMode mode,
                                                             boolean penalties, boolean spectating) {
        var input = new Input();
        input.mode = mode;
        input.penaltiesEnabled = penalties;
        input.spectatingEnabled = spectating;

        var settings = input.build();

        assertEquals(mode, settings.mode());
        assertEquals(penalties, settings.penaltiesEnabled());
        assertEquals(spectating, settings.spectatingEnabled());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "  Optional description\n"})
    void preservesAcceptedTitleAndOptionalDescriptionExactly(String description) {
        var input = new Input();
        input.title = "  A game\n";
        input.description = description;

        var settings = input.build();

        assertEquals(input.title, settings.title());
        assertEquals(description, settings.description());
    }

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void acceptsEveryDifficulty(Difficulty difficulty) {
        var input = new Input();
        input.difficulty = difficulty;

        assertEquals(difficulty, input.build().difficulty());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("ruleViolations")
    void rejectsBusinessRuleViolationsWithTheDomainException(String name, Consumer<Input> change,
            String message) {
        var input = new Input();
        change.accept(input);

        var thrown = assertThrows(InvalidGameConfigurationException.class, input::build);

        assertEquals(message, thrown.getMessage());
    }

    private static Stream<Arguments> ruleViolations() {
        String title = "Configuration title must not be null or blank";
        String required = "Difficulty and game mode must not be null";
        return Stream.of(
                Arguments.of("FR-008 null title", (Consumer<Input>) input -> input.title = null, title),
                Arguments.of("FR-008 empty title", (Consumer<Input>) input -> input.title = "", title),
                Arguments.of("FR-008 blank title", (Consumer<Input>) input -> input.title = " \t\n", title),
                Arguments.of("FR-008 Unicode blank title", (Consumer<Input>) input -> input.title = " ", title),
                Arguments.of("FR-011 null difficulty", (Consumer<Input>) input -> input.difficulty = null, required),
                Arguments.of("FR-012 null mode", (Consumer<Input>) input -> input.mode = null, required),
                Arguments.of("FR-013 Guided penalties", (Consumer<Input>) input -> input.penaltiesEnabled = true,
                        "Penalties can only be enabled in Challenge Mode"));
    }

    private static final class Input {
        private String title = "Game";
        private String description;
        private Difficulty difficulty = Difficulty.EASY;
        private GameMode mode = GameMode.GUIDED;
        private boolean penaltiesEnabled;
        private boolean spectatingEnabled;

        private GameSettings build() {
            return new GameSettings(title, description, difficulty, mode, penaltiesEnabled, spectatingEnabled);
        }
    }
}
