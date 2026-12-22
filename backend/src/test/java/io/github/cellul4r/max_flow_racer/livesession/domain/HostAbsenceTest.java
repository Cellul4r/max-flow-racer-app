package io.github.cellul4r.max_flow_racer.livesession.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;

/**
 * How long the host has been away, and what that means at a given server
 * time (FR-106, FR-109): a 2-minute grace period, then up to 5 minutes of
 * recoverable suspension, then the game is due to close.
 */
class HostAbsenceTest {

    private static final Instant LEFT = Instant.parse("2026-12-22T10:00:00Z");
    private static final Instant SUSPENDS = Instant.parse("2026-12-22T10:02:00Z");
    private static final Instant CLOSES = Instant.parse("2026-12-22T10:07:00Z");
    private static final Duration ONE_NANO = Duration.ofNanos(1);

    @Test
    void theGraceLastsTwoMinutesAndTheSuspensionFiveMore() {
        assertEquals(Duration.ofMinutes(2), HostAbsence.GRACE);
        assertEquals(Duration.ofMinutes(5), HostAbsence.SUSPENSION);
    }

    @Test
    void aPresentHostHasNoAbsenceTimes() {
        HostAbsence present = HostAbsence.none();

        assertEquals(Optional.empty(), present.since());
        assertEquals(Optional.empty(), present.suspendsAt());
        assertEquals(Optional.empty(), present.closesAt());
        assertEquals(HostAbsenceState.PRESENT, present.stateAt(CLOSES.plusSeconds(3600)));
    }

    @Test
    void anAbsenceSuspendsAfterTheGraceAndClosesAfterTheSuspension() {
        HostAbsence away = HostAbsence.since(LEFT);

        assertEquals(Optional.of(LEFT), away.since());
        assertEquals(Optional.of(SUSPENDS), away.suspendsAt());
        assertEquals(Optional.of(CLOSES), away.closesAt());
    }

    @Test
    void theHostIsInTheGracePeriodUpToButNotAtTwoMinutes() {
        HostAbsence away = HostAbsence.since(LEFT);

        assertEquals(HostAbsenceState.GRACE, away.stateAt(LEFT));
        assertEquals(HostAbsenceState.GRACE, away.stateAt(SUSPENDS.minus(ONE_NANO)));
        assertEquals(HostAbsenceState.SUSPENDED, away.stateAt(SUSPENDS));
    }

    @Test
    void theGameIsSuspendedUpToButNotAtSevenMinutes() {
        HostAbsence away = HostAbsence.since(LEFT);

        assertEquals(HostAbsenceState.SUSPENDED, away.stateAt(CLOSES.minus(ONE_NANO)));
        assertEquals(HostAbsenceState.CLOSE_DUE, away.stateAt(CLOSES));
        assertEquals(HostAbsenceState.CLOSE_DUE, away.stateAt(CLOSES.plusSeconds(3600)));
    }

    @Test
    void aClockThatStepsBackBeforeTheDisconnectStillCountsAsGrace() {
        assertEquals(HostAbsenceState.GRACE, HostAbsence.since(LEFT).stateAt(LEFT.minusSeconds(1)));
    }

    @Test
    void refusesMissingTimes() {
        assertThrows(IllegalArgumentException.class, () -> HostAbsence.since(null));
        assertThrows(IllegalArgumentException.class, () -> new HostAbsence(null));
        assertThrows(IllegalArgumentException.class, () -> HostAbsence.none().stateAt(null));
    }
}
