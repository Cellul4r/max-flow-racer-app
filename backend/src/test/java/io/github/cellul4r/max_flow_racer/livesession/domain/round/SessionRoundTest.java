package io.github.cellul4r.max_flow_racer.livesession.domain.round;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * One round's lifecycle: PENDING, started with its times, then ended with a
 * reason. Round numbering and time limits are checked by the RoundSchedule
 * that holds the round.
 */
class SessionRoundTest {

    private static final Instant WHISTLE = Instant.parse("2026-12-07T10:00:00Z");
    private static final Instant GO = Instant.parse("2026-12-07T10:00:05Z");
    private static final Instant STOP = Instant.parse("2026-12-07T10:10:05Z");
    private static final RoundTiming TIMES = new RoundTiming(WHISTLE, GO, STOP);
    private static final Duration ONE_NANO = Duration.ofNanos(1);

    @Test
    void pendingHasNoTimesAndNoEnding() {
        SessionRound round = pending();

        assertEquals(new SessionRound(1, 41, 10, RoundState.PENDING, Optional.empty(), Optional.empty()), round);
        assertFalse(round.isStarted());
        assertFalse(round.isRunning());
        assertFalse(round.isEnded());
    }

    @Test
    void rejectsANonPositiveProblemOrMissingValues() {
        assertThrows(IllegalArgumentException.class, () -> SessionRound.pending(1, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> SessionRound.pending(1, -1, 10));
        assertThrows(IllegalArgumentException.class, () -> round(null, Optional.empty(), Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> round(RoundState.PENDING, null, Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> round(RoundState.PENDING, Optional.empty(), null));
    }

    @ParameterizedTest
    @MethodSource("statesWithoutTheirTimes")
    void rejectsAStateWithoutExactlyItsTimes(RoundState state, Optional<RoundTiming> timing,
            Optional<RoundEnding> ending) {
        assertThrows(IllegalArgumentException.class, () -> round(state, timing, ending));
    }

    static Stream<Arguments> statesWithoutTheirTimes() {
        Optional<RoundEnding> hostEnd = Optional.of(new RoundEnding(GO, RoundEndReason.HOST));
        return Stream.of(
                arguments(RoundState.PENDING, Optional.of(TIMES), Optional.empty()),
                arguments(RoundState.PENDING, Optional.empty(), hostEnd),
                arguments(RoundState.COUNTDOWN, Optional.empty(), Optional.empty()),
                arguments(RoundState.COUNTDOWN, Optional.of(TIMES), hostEnd),
                arguments(RoundState.ACTIVE, Optional.empty(), Optional.empty()),
                arguments(RoundState.ACTIVE, Optional.of(TIMES), hostEnd),
                arguments(RoundState.ENDED, Optional.of(TIMES), Optional.empty()),
                arguments(RoundState.ENDED, Optional.empty(), hostEnd));
    }

    @Test
    void rejectsADeadlineThatIsNotTheStartPlusTheTimeLimit() {
        var nineMinutes = Optional.of(new RoundTiming(WHISTLE, GO, GO.plus(Duration.ofMinutes(9))));

        assertThrows(IllegalArgumentException.class, () -> round(RoundState.COUNTDOWN, nineMinutes, Optional.empty()));
    }

    @Test
    void acceptsEndingsThatFitTheRoundsTimes() {
        ended(new RoundEnding(STOP, RoundEndReason.TIME_UP));
        ended(new RoundEnding(WHISTLE, RoundEndReason.HOST));
        ended(new RoundEnding(STOP.minus(ONE_NANO), RoundEndReason.HOST));
        ended(new RoundEnding(GO, RoundEndReason.ALL_FINISHED));
        ended(new RoundEnding(STOP.minus(ONE_NANO), RoundEndReason.ALL_FINISHED));
    }

    @Test
    void rejectsEndingsThatDoNotFitTheRoundsTimes() {
        // Time is up exactly at the deadline, never before or after it.
        assertThrows(IllegalArgumentException.class, () -> ended(new RoundEnding(GO, RoundEndReason.TIME_UP)));
        assertThrows(IllegalArgumentException.class,
                () -> ended(new RoundEnding(STOP.plusSeconds(1), RoundEndReason.TIME_UP)));
        // The host stops a round from its countdown up to, not at, its deadline.
        assertThrows(IllegalArgumentException.class, () -> ended(new RoundEnding(STOP, RoundEndReason.HOST)));
        assertThrows(IllegalArgumentException.class,
                () -> ended(new RoundEnding(WHISTLE.minus(ONE_NANO), RoundEndReason.HOST)));
        // Nobody can finish during the countdown or from the deadline on.
        assertThrows(IllegalArgumentException.class,
                () -> ended(new RoundEnding(GO.minus(ONE_NANO), RoundEndReason.ALL_FINISHED)));
        assertThrows(IllegalArgumentException.class,
                () -> ended(new RoundEnding(STOP, RoundEndReason.ALL_FINISHED)));
    }

    @Test
    void rejectsAnEndingWithoutTimeOrReason() {
        assertThrows(IllegalArgumentException.class, () -> new RoundEnding(null, RoundEndReason.HOST));
        assertThrows(IllegalArgumentException.class, () -> new RoundEnding(GO, null));
    }

    @Test
    void startWritesTheTimesAndCountsDown() {
        SessionRound round = pending().start(WHISTLE);

        assertEquals(RoundState.COUNTDOWN, round.state());
        assertEquals(Optional.of(TIMES), round.timing());
        assertEquals(Optional.empty(), round.ending());
        assertTrue(round.isStarted());
        assertTrue(round.isRunning());
        assertFalse(round.isEnded());
    }

    @Test
    void startRejectsARoundThatAlreadyStarted() {
        SessionRound started = pending().start(WHISTLE);

        assertThrows(IllegalStateException.class, () -> started.start(GO));
    }

    /** The host's "Start now": the round starts at once and still runs for its whole time limit. */
    @Test
    void skippingTheCountdownStartsTheRoundNowWithItsWholeTimeLimit() {
        Instant now = WHISTLE.plusSeconds(2);

        SessionRound round = pending().start(WHISTLE).skipCountdown(now);

        assertEquals(round(RoundState.ACTIVE,
                Optional.of(new RoundTiming(WHISTLE, now, now.plus(Duration.ofMinutes(10)))), Optional.empty()), round);
        assertTrue(round.isOpenAt(now));
        assertTrue(round.hasStartedAt(now));
    }

    @Test
    void aCountdownThatIsOverHasNothingToSkip() {
        SessionRound started = pending().start(WHISTLE);

        assertEquals(started, started.skipCountdown(GO));
        assertEquals(started, started.skipCountdown(STOP));
    }

    /** Clocks that disagree, or a skip in the very moment the countdown starts, leave the countdown as it is. */
    @Test
    void aSkipNotAfterTheCountdownsStartChangesNothing() {
        SessionRound started = pending().start(WHISTLE);

        assertEquals(started, started.skipCountdown(WHISTLE));
        assertEquals(started, started.skipCountdown(WHISTLE.minusSeconds(1)));
    }

    @Test
    void skippingRejectsARoundThatIsNotRunning() {
        assertThrows(IllegalStateException.class, () -> pending().skipCountdown(WHISTLE));
        assertThrows(IllegalStateException.class,
                () -> ended(new RoundEnding(GO, RoundEndReason.HOST)).skipCountdown(GO));
    }

    @Test
    void stateAtReadsTheTimesNotTheStoredState() {
        SessionRound started = pending().start(WHISTLE);

        assertEquals(RoundState.PENDING, pending().stateAt(GO));
        assertEquals(RoundState.COUNTDOWN, started.stateAt(GO.minus(ONE_NANO)));
        assertEquals(RoundState.ACTIVE, started.stateAt(GO));
        // Past the deadline the round stays ACTIVE until it is ended; it is then overdue.
        assertEquals(RoundState.ACTIVE, started.stateAt(STOP.plusSeconds(30)));
        assertEquals(RoundState.ENDED, started.end(RoundEndReason.HOST, GO).stateAt(GO));
    }

    @Test
    void isOpenOnlyWhileRunningFromTheStartUpToTheDeadline() {
        SessionRound started = pending().start(WHISTLE);

        assertFalse(pending().isOpenAt(GO));
        assertFalse(started.isOpenAt(GO.minus(ONE_NANO)));
        assertTrue(started.isOpenAt(GO));
        assertTrue(started.isOpenAt(STOP.minus(ONE_NANO)));
        assertFalse(started.isOpenAt(STOP));
        assertFalse(started.end(RoundEndReason.HOST, GO).isOpenAt(GO.plusSeconds(1)));
    }

    @Test
    void hasStartedOnlyOnceTheCountdownIsOver() {
        SessionRound started = pending().start(WHISTLE);

        assertFalse(pending().hasStartedAt(GO));
        assertFalse(started.hasStartedAt(GO.minus(ONE_NANO)));
        assertTrue(started.hasStartedAt(GO));
        assertTrue(started.hasStartedAt(STOP.plusSeconds(60)));
        assertTrue(started.end(RoundEndReason.HOST, GO.plusSeconds(30)).hasStartedAt(GO.plusSeconds(60)));
        assertTrue(started.end(RoundEndReason.ALL_FINISHED, GO.plusSeconds(30)).hasStartedAt(GO.plusSeconds(60)));
    }

    @Test
    void isOverdueWhenRunningAtOrPastTheDeadline() {
        SessionRound started = pending().start(WHISTLE);

        assertFalse(pending().isOverdueAt(STOP));
        assertFalse(started.isOverdueAt(STOP.minus(ONE_NANO)));
        assertTrue(started.isOverdueAt(STOP));
        assertFalse(started.end(RoundEndReason.TIME_UP, STOP).isOverdueAt(STOP.plusSeconds(1)));
    }

    @Test
    void anEndBeforeTheDeadlineKeepsItsReasonAndTime() {
        SessionRound ended = pending().start(WHISTLE).end(RoundEndReason.HOST, GO.plusSeconds(30));

        assertEquals(RoundState.ENDED, ended.state());
        assertEquals(Optional.of(TIMES), ended.timing());
        assertEquals(Optional.of(new RoundEnding(GO.plusSeconds(30), RoundEndReason.HOST)), ended.ending());
        assertTrue(ended.isEnded());
        assertFalse(ended.isRunning());
    }

    @Test
    void theHostMayStopARoundDuringItsCountdown() {
        SessionRound ended = pending().start(WHISTLE).end(RoundEndReason.HOST, WHISTLE.plusSeconds(2));

        assertEquals(Optional.of(new RoundEnding(WHISTLE.plusSeconds(2), RoundEndReason.HOST)), ended.ending());
    }

    @ParameterizedTest
    @EnumSource(RoundEndReason.class)
    void anyEndFromTheDeadlineOnIsTimeUpAtTheDeadline(RoundEndReason reason) {
        SessionRound ended = pending().start(WHISTLE).end(reason, STOP.plusSeconds(90));

        assertEquals(Optional.of(new RoundEnding(STOP, RoundEndReason.TIME_UP)), ended.ending());
    }

    @Test
    void timeUpBeforeTheDeadlineIsRejected() {
        SessionRound started = pending().start(WHISTLE);

        assertThrows(IllegalArgumentException.class, () -> started.end(RoundEndReason.TIME_UP, GO));
    }

    @Test
    void endRejectsARoundThatIsNotRunning() {
        SessionRound ended = pending().start(WHISTLE).end(RoundEndReason.HOST, GO);

        assertThrows(IllegalStateException.class, () -> pending().end(RoundEndReason.HOST, GO));
        assertThrows(IllegalStateException.class, () -> ended.end(RoundEndReason.HOST, GO));
    }

    private static SessionRound pending() {
        return SessionRound.pending(1, 41, 10);
    }

    private static SessionRound round(RoundState state, Optional<RoundTiming> timing, Optional<RoundEnding> ending) {
        return new SessionRound(1, 41, 10, state, timing, ending);
    }

    private static SessionRound ended(RoundEnding ending) {
        return round(RoundState.ENDED, Optional.of(TIMES), Optional.of(ending));
    }
}
