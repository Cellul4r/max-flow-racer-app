package io.github.cellul4r.max_flow_racer.livesession.domain.round;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

/** The three times written when a round starts, and what they say at a given server time. */
class RoundTimingTest {

    private static final Instant WHISTLE = Instant.parse("2026-12-07T10:00:00Z");
    private static final Instant GO = Instant.parse("2026-12-07T10:00:05Z");
    private static final Instant STOP = Instant.parse("2026-12-07T10:10:05Z");
    private static final Duration ONE_NANO = Duration.ofNanos(1);

    @Test
    void startingAtCountsDownFiveSecondsThenRunsForTheTimeLimit() {
        RoundTiming timing = RoundTiming.startingAt(WHISTLE, 10);

        assertEquals(new RoundTiming(WHISTLE, GO, STOP), timing);
        assertEquals(Duration.ofSeconds(5), RoundTiming.COUNTDOWN);
    }

    @Test
    void countsDownUntilTheStart() {
        RoundTiming timing = new RoundTiming(WHISTLE, GO, STOP);

        assertTrue(timing.isCountingDownAt(WHISTLE));
        assertTrue(timing.isCountingDownAt(GO.minus(ONE_NANO)));
        assertFalse(timing.isCountingDownAt(GO));
    }

    @Test
    void isOpenFromTheStartUpToButNotAtTheDeadline() {
        RoundTiming timing = new RoundTiming(WHISTLE, GO, STOP);

        assertFalse(timing.isOpenAt(WHISTLE));
        assertFalse(timing.isOpenAt(GO.minus(ONE_NANO)));
        assertTrue(timing.isOpenAt(GO));
        assertTrue(timing.isOpenAt(STOP.minus(ONE_NANO)));
        assertFalse(timing.isOpenAt(STOP));
        assertFalse(timing.isOpenAt(STOP.plusSeconds(60)));
    }

    @Test
    void isOverFromTheDeadline() {
        RoundTiming timing = new RoundTiming(WHISTLE, GO, STOP);

        assertFalse(timing.isOverAt(STOP.minus(ONE_NANO)));
        assertTrue(timing.isOverAt(STOP));
        assertTrue(timing.isOverAt(STOP.plusSeconds(60)));
    }

    @Test
    void acceptsAnotherCountdownLengthSoOldRoundsStillLoad() {
        Instant earlierGo = WHISTLE.plusSeconds(3);

        assertEquals(earlierGo, new RoundTiming(WHISTLE, earlierGo, STOP).startedAt());
    }

    @Test
    void rejectsMissingTimes() {
        assertThrows(IllegalArgumentException.class, () -> new RoundTiming(null, GO, STOP));
        assertThrows(IllegalArgumentException.class, () -> new RoundTiming(WHISTLE, null, STOP));
        assertThrows(IllegalArgumentException.class, () -> new RoundTiming(WHISTLE, GO, null));
        assertThrows(IllegalArgumentException.class, () -> RoundTiming.startingAt(null, 10));
    }

    @Test
    void rejectsAStartThatIsNotAfterTheCountdownStart() {
        assertThrows(IllegalArgumentException.class, () -> new RoundTiming(WHISTLE, WHISTLE, STOP));
        assertThrows(IllegalArgumentException.class, () -> new RoundTiming(GO, WHISTLE, STOP));
    }

    @Test
    void rejectsADeadlineThatIsNotAfterTheStart() {
        assertThrows(IllegalArgumentException.class, () -> new RoundTiming(WHISTLE, GO, GO));
        assertThrows(IllegalArgumentException.class, () -> new RoundTiming(WHISTLE, GO, WHISTLE));
    }

    @Test
    void rejectsANonPositiveTimeLimit() {
        assertThrows(IllegalArgumentException.class, () -> RoundTiming.startingAt(WHISTLE, 0));
    }
}
