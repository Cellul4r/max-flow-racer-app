package io.github.cellul4r.max_flow_racer.gameconfiguration.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.Difficulty;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GameConfigurationTest {

    private static final Instant CREATED = Instant.parse("2026-11-08T00:00:00Z");

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void acceptsCompleteRoundsWithCustomDurationsAndRepeatedProblemIds(int count) {
        var input = new Input();
        input.difficulty = Difficulty.values()[count - 1];
        input.rounds = IntStream.rangeClosed(1, count)
                .mapToObj(number -> new RoundConfiguration(1, number, 42, number * 7))
                .toList();

        var configuration = input.build();

        assertEquals(input.rounds, configuration.rounds());
        assertEquals(input.difficulty, configuration.difficulty());
        assertEquals(0, configuration.revision());
        assertEquals(CREATED, configuration.createdAt());
        assertEquals(CREATED, configuration.updatedAt());
    }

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

        var configuration = input.build();

        assertEquals(mode, configuration.mode());
        assertEquals(penalties, configuration.penaltiesEnabled());
        assertEquals(spectating, configuration.spectatingEnabled());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "  Optional description\n"})
    void preservesAcceptedTitleAndOptionalDescriptionExactly(String description) {
        var input = new Input();
        input.title = "  A game\n";
        input.description = description;

        var configuration = input.build();

        assertEquals(input.title, configuration.title());
        assertEquals(description, configuration.description());
    }

    @Test
    void acceptsMaximumPositiveIdsAndRestoredRevisionWithLaterUpdateTime() {
        var input = new Input();
        input.id = Long.MAX_VALUE;
        input.ownerId = Long.MAX_VALUE;
        input.revision = Long.MAX_VALUE;
        input.updatedAt = CREATED.plusSeconds(1);
        input.rounds = List.of(new RoundConfiguration(Long.MAX_VALUE, 1, Long.MAX_VALUE, Integer.MAX_VALUE));

        var configuration = input.build();

        assertEquals(Long.MAX_VALUE, configuration.id());
        assertEquals(Long.MAX_VALUE, configuration.ownerId());
        assertEquals(Long.MAX_VALUE, configuration.revision());
        assertEquals(CREATED.plusSeconds(1), configuration.updatedAt());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidSettings")
    void rejectsInvalidSettings(String name, Consumer<Input> change) {
        var input = new Input();
        change.accept(input);

        assertThrows(IllegalArgumentException.class, input::build);
    }

    private static Stream<Arguments> invalidSettings() {
        return Stream.of(
                invalid("zero configuration ID", input -> input.id = 0),
                invalid("negative configuration ID", input -> input.id = Long.MIN_VALUE),
                invalid("zero owner ID", input -> input.ownerId = 0),
                invalid("negative owner ID", input -> input.ownerId = Long.MIN_VALUE),
                invalid("null title", input -> input.title = null),
                invalid("empty title", input -> input.title = ""),
                invalid("blank title", input -> input.title = " \t\n"),
                invalid("Unicode blank title", input -> input.title = "\u2003"),
                invalid("null difficulty", input -> input.difficulty = null),
                invalid("null mode", input -> input.mode = null),
                invalid("Guided penalties", input -> input.penaltiesEnabled = true),
                invalid("negative revision", input -> input.revision = -1),
                invalid("minimum long revision", input -> input.revision = Long.MIN_VALUE),
                invalid("null creation time", input -> input.createdAt = null),
                invalid("null update time", input -> input.updatedAt = null),
                invalid("update before creation", input -> input.updatedAt = CREATED.minusNanos(1)));
    }

    private static Arguments invalid(String name, Consumer<Input> change) {
        return Arguments.of(name, change);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidRounds")
    void rejectsIncompleteOrInconsistentRoundMembership(String name, List<RoundConfiguration> rounds) {
        var input = new Input();
        input.rounds = rounds;

        assertThrows(IllegalArgumentException.class, input::build);
    }

    private static Stream<Arguments> invalidRounds() {
        return Stream.of(
                Arguments.of("null rounds", (List<RoundConfiguration>) null),
                Arguments.of("empty rounds", List.of()),
                Arguments.of("four rounds", List.of(round(1), round(2), round(3), round(1))),
                Arguments.of("null round", Arrays.asList(round(1), null)),
                Arguments.of("another parent", List.of(new RoundConfiguration(2, 1, 42, 7))),
                Arguments.of("duplicate round number", List.of(round(1), round(1))),
                Arguments.of("out of order", List.of(round(2), round(1))),
                Arguments.of("missing first round", List.of(round(2))),
                Arguments.of("numbering gap", List.of(round(1), round(3))));
    }

    @Test
    void copiesCallerOwnedRoundsAndExposesAnUnmodifiableList() {
        RoundConfiguration first = round(1);
        var original = new ArrayList<>(List.of(first));
        var input = new Input();
        input.rounds = original;

        var configuration = input.build();
        original.set(0, new RoundConfiguration(1, 1, 99, 90));
        original.add(round(2));

        assertEquals(List.of(first), configuration.rounds());
        assertThrows(UnsupportedOperationException.class, () -> configuration.rounds().add(round(2)));
    }

    private static RoundConfiguration round(int number) {
        return new RoundConfiguration(1, number, 42, 7);
    }

    private static final class Input {
        private long id = 1;
        private long ownerId = 2;
        private String title = "Game";
        private String description;
        private Difficulty difficulty = Difficulty.EASY;
        private GameMode mode = GameMode.GUIDED;
        private boolean penaltiesEnabled;
        private boolean spectatingEnabled;
        private long revision;
        private Instant createdAt = CREATED;
        private Instant updatedAt = CREATED;
        private List<RoundConfiguration> rounds = List.of(round(1));

        private GameConfiguration build() {
            return new GameConfiguration(id, ownerId, title, description, difficulty, mode,
                    penaltiesEnabled, spectatingEnabled, revision, createdAt, updatedAt, rounds);
        }
    }
}
