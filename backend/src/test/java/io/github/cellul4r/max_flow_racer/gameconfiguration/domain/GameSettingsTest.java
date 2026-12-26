package io.github.cellul4r.max_flow_racer.gameconfiguration.domain;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;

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
    @ValueSource(ints = {1, 100})
    void acceptsTitlesUpToMaxLength(int length) {
        var input = new Input();
        input.title = "a".repeat(length);

        assertEquals(input.title, input.build().title());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 500})
    void acceptsDescriptionsUpToMaxLength(int length) {
        var input = new Input();
        input.description = "d".repeat(length);

        assertEquals(input.description, input.build().description());
    }

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void acceptsEveryDifficulty(Difficulty difficulty) {
        var input = new Input();
        input.difficulty = difficulty;

        assertEquals(difficulty, input.build().difficulty());
    }

    /**
     * A rule the host can break names the field it is about and says what to do, in the same
     * sentence the editor's form shows; a missing difficulty or mode is a programming mistake.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("ruleViolations")
    void rejectsBusinessRuleViolationsWithTheDomainException(String name, Consumer<Input> change,
            String message, String field) {
        var input = new Input();
        change.accept(input);

        var thrown = assertThrows(InvalidGameConfigurationException.class, input::build);

        assertEquals(message, thrown.getMessage());
        assertEquals(Optional.ofNullable(field), thrown.field());
    }

    private static Stream<Arguments> ruleViolations() {
        String title = "Enter a title.";
        String required = "Difficulty and game mode must not be null";
        return Stream.of(
                Arguments.of("FR-008 null title", (Consumer<Input>) input -> input.title = null, title, "title"),
                Arguments.of("FR-008 empty title", (Consumer<Input>) input -> input.title = "", title, "title"),
                Arguments.of("FR-008 blank title", (Consumer<Input>) input -> input.title = " \t\n", title, "title"),
                Arguments.of("FR-008 Unicode blank title", (Consumer<Input>) input -> input.title = " ", title,
                        "title"),
                Arguments.of("FR-008 blank title over max length", (Consumer<Input>) input -> input.title = " ".repeat(101),
                        title, "title"),
                Arguments.of("FR-008 title over 100 chars", (Consumer<Input>) input -> input.title = "a".repeat(101),
                        "Keep the title to 100 characters or fewer.", "title"),
                Arguments.of("FR-008 description over 500 chars",
                        (Consumer<Input>) input -> input.description = "d".repeat(501),
                        "Keep the description to 500 characters or fewer.", "description"),
                Arguments.of("FR-011 null difficulty", (Consumer<Input>) input -> input.difficulty = null, required,
                        null),
                Arguments.of("FR-012 null mode", (Consumer<Input>) input -> input.mode = null, required, null),
                Arguments.of("FR-013 Guided penalties", (Consumer<Input>) input -> input.penaltiesEnabled = true,
                        "Penalties are only available in Challenge Mode.", "penaltiesEnabled"));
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
