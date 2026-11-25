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
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Technical integrity and round membership of a saved configuration. The
 * settings business rules are covered by {@link GameSettingsTest}.
 */
class GameConfigurationTest {

    private static final Instant CREATED = Instant.parse("2026-11-08T00:00:00Z");
    private static final GameSettings SETTINGS =
            new GameSettings("Game", null, Difficulty.EASY, GameMode.GUIDED, false, false);

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void acceptsCompleteRoundsWithCustomDurationsAndRepeatedProblemIds(int count) {
        var input = new Input();
        input.settings = new GameSettings("Game", null, Difficulty.values()[count - 1], GameMode.GUIDED, false, false);
        input.rounds = IntStream.rangeClosed(1, count)
                .mapToObj(number -> new RoundConfiguration(1, number, 42, number * 7))
                .toList();

        var configuration = input.build();

        assertEquals(input.rounds, configuration.rounds());
        assertEquals(input.settings, configuration.settings());
        assertEquals(0, configuration.revision());
        assertEquals(CREATED, configuration.createdAt());
        assertEquals(CREATED, configuration.updatedAt());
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
    @MethodSource("invalidIntegrity")
    void rejectsTechnicallyInvalidSnapshots(String name, Consumer<Input> change) {
        var input = new Input();
        change.accept(input);

        assertThrows(IllegalArgumentException.class, input::build);
    }

    private static Stream<Arguments> invalidIntegrity() {
        return Stream.of(
                invalid("zero configuration ID", input -> input.id = 0),
                invalid("negative configuration ID", input -> input.id = Long.MIN_VALUE),
                invalid("zero owner ID", input -> input.ownerId = 0),
                invalid("negative owner ID", input -> input.ownerId = Long.MIN_VALUE),
                invalid("null settings", input -> input.settings = null),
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
        private GameSettings settings = SETTINGS;
        private long revision;
        private Instant createdAt = CREATED;
        private Instant updatedAt = CREATED;
        private List<RoundConfiguration> rounds = List.of(round(1));

        private GameConfiguration build() {
            return new GameConfiguration(id, ownerId, settings, revision, createdAt, updatedAt, rounds);
        }
    }
}
