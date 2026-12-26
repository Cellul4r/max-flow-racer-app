package io.github.cellul4r.max_flow_racer.livesession.domain.results;

import static io.github.cellul4r.max_flow_racer.livesession.domain.LiveSessionDomainFixtures.WHISTLE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundTiming;

/**
 * Points for a verified finish: round(1000 x time left / time limit), minus
 * 50 per wrong final answer up to 250 when penalties are on, never below 0
 * (FR-077 to FR-080).
 */
class RoundScoringTest {

    /** A 5-minute round: 300 seconds from the start to the deadline. */
    private static final RoundTiming TIMING = RoundTiming.startingAt(WHISTLE, 5);
    private static final Instant START = TIMING.startedAt();
    private static final Instant DEADLINE = TIMING.deadlineAt();

    @Test
    void aFinishAtTheStartEarnsEveryPoint() {
        assertEquals(1000, RoundScoring.points(TIMING, START, 0, false));
    }

    @Test
    void aFinishAtTheDeadlineEarnsNothing() {
        assertEquals(0, RoundScoring.points(TIMING, DEADLINE, 0, false));
    }

    @ParameterizedTest(name = "{0} s left -> {1} points")
    @CsvSource({
            "150, 500",
            "100, 333",
            "200, 667",
            "30, 100"
    })
    void pointsFollowTheShareOfTimeLeft(long secondsLeft, int expected) {
        assertEquals(expected, RoundScoring.points(TIMING, DEADLINE.minusSeconds(secondsLeft), 0, false));
    }

    @Test
    void halfAPointRoundsUp() {
        // 0.15 s of 300 s left is exactly 0.5 points.
        assertEquals(1, RoundScoring.points(TIMING, DEADLINE.minusMillis(150), 0, false));
        assertEquals(0, RoundScoring.points(TIMING, DEADLINE.minusMillis(150).plusNanos(1_000), 0, false));
    }

    @ParameterizedTest(name = "{0} wrong final answers -> {1} points")
    @CsvSource({
            "0, 1000",
            "1, 950",
            "5, 750",
            "9, 750",
            "2147483647, 750"
    })
    void eachWrongFinalAnswerCosts50UpTo250WhenPenaltiesAreOn(int incorrectFinals, int expected) {
        assertEquals(expected, RoundScoring.points(TIMING, START, incorrectFinals, true));
    }

    @Test
    void wrongFinalAnswersCostNothingWhenPenaltiesAreOff() {
        assertEquals(1000, RoundScoring.points(TIMING, START, 4, false));
    }

    @Test
    void pointsNeverFallBelowZero() {
        assertEquals(0, RoundScoring.points(TIMING, DEADLINE.minusSeconds(30), 5, true));
    }

    @Test
    void aFinishOutsideTheRoundIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> RoundScoring.points(TIMING, START.minusNanos(1_000), 0, false));
        assertThrows(IllegalArgumentException.class,
                () -> RoundScoring.points(TIMING, DEADLINE.plusNanos(1_000), 0, false));
    }

    @Test
    void missingValuesAndANegativeCountAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> RoundScoring.points(null, START, 0, false));
        assertThrows(IllegalArgumentException.class, () -> RoundScoring.points(TIMING, null, 0, false));
        assertThrows(IllegalArgumentException.class, () -> RoundScoring.points(TIMING, START, -1, true));
    }
}
