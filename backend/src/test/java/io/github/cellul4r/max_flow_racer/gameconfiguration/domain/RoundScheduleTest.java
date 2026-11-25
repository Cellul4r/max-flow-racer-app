package io.github.cellul4r.max_flow_racer.gameconfiguration.domain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RoundScheduleTest {
    private static final String COUNT = "Configuration must contain between 1 and 3 rounds";
    private static final String NULL_ENTRY = "Configuration rounds must not contain null entries";
    private static final String NUMBERING = "Rounds must be numbered consecutively from 1";
    private static final String TIME_LIMIT = "Round time limits must be positive whole minutes";

    /** The smallest round shape; the schedule only reads number and time limit. */
    private record Round(int roundNumber, int timeLimitMinutes) implements ScheduledRound {
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void acceptsOneToThreeConsecutivelyNumberedRoundsWithTheirOwnLimits(int count) {
        List<Round> rounds = IntStream.rangeClosed(1, count)
                .mapToObj(number -> new Round(number, number * 7))
                .toList();

        assertEquals(rounds, new RoundSchedule<>(rounds).rounds());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 45, Integer.MAX_VALUE})
    void acceptsAnyPositiveWholeMinuteLimit(int minutes) {
        assertEquals(minutes, new RoundSchedule<>(List.of(new Round(1, minutes))).rounds().getFirst()
                .timeLimitMinutes());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("ruleViolations")
    void rejectsScheduleRuleViolationsWithTheDomainException(String name, List<Round> rounds, String message) {
        var thrown = assertThrows(InvalidGameConfigurationException.class, () -> new RoundSchedule<>(rounds));

        assertEquals(message, thrown.getMessage());
    }

    private static Stream<Arguments> ruleViolations() {
        return Stream.of(
                Arguments.of("FR-009 null rounds", null, COUNT),
                Arguments.of("FR-009 no rounds", List.of(), COUNT),
                Arguments.of("FR-009 four rounds", List.of(round(1), round(2), round(3), round(4)), COUNT),
                Arguments.of("null round", Arrays.asList(round(1), null), NULL_ENTRY),
                Arguments.of("FR-009 duplicate number", List.of(round(1), round(1)), NUMBERING),
                Arguments.of("FR-009 out of order", List.of(round(2), round(1)), NUMBERING),
                Arguments.of("FR-009 missing first", List.of(round(2)), NUMBERING),
                Arguments.of("FR-009 numbering gap", List.of(round(1), round(3)), NUMBERING),
                Arguments.of("FR-009 zero number", List.of(round(0)), NUMBERING),
                Arguments.of("FR-009 negative number", List.of(round(-1)), NUMBERING),
                Arguments.of("FR-010 zero minutes", List.of(new Round(1, 0)), TIME_LIMIT),
                Arguments.of("FR-010 negative minutes", List.of(new Round(1, -1)), TIME_LIMIT),
                Arguments.of("FR-010 minimum int minutes", List.of(new Round(1, Integer.MIN_VALUE)), TIME_LIMIT),
                Arguments.of("FR-010 invalid last round", List.of(round(1), new Round(2, 0)), TIME_LIMIT));
    }

    @Test
    void copiesCallerOwnedRoundsAndExposesAnUnmodifiableList() {
        Round first = round(1);
        var original = new ArrayList<>(List.of(first));

        var schedule = new RoundSchedule<>(original);
        original.set(0, new Round(1, 90));
        original.add(round(2));

        assertEquals(List.of(first), schedule.rounds());
        assertThrows(UnsupportedOperationException.class, () -> schedule.rounds().add(round(2)));
    }

    @Test
    void schedulesWithEqualRoundsAreEqual() {
        assertEquals(new RoundSchedule<>(List.of(round(1), round(2))),
                new RoundSchedule<>(new ArrayList<>(List.of(round(1), round(2)))));
    }

    private static Round round(int number) {
        return new Round(number, 7);
    }
}
