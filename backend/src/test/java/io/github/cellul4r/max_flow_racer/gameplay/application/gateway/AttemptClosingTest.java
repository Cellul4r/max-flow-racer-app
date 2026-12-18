package io.github.cellul4r.max_flow_racer.gameplay.application.gateway;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;

class AttemptClosingTest {

    @Test
    void aFinishKeepsItsPointsAndEveryOtherEndingHasNone() {
        assertDoesNotThrow(() -> new AttemptClosing(1, AttemptStatus.VERIFIED_FINISHED, 1000));
        assertDoesNotThrow(() -> new AttemptClosing(1, AttemptStatus.VERIFIED_FINISHED, 0));
        assertDoesNotThrow(() -> new AttemptClosing(1, AttemptStatus.TIMEOUT, 0));
        assertDoesNotThrow(() -> new AttemptClosing(1, AttemptStatus.ENDED_BY_HOST, 0));
    }

    @Test
    void aClosedAttemptIsNeverStillSolving() {
        assertThrows(IllegalArgumentException.class, () -> new AttemptClosing(1, AttemptStatus.SOLVING, 0));
        assertThrows(IllegalArgumentException.class, () -> new AttemptClosing(1, null, 0));
    }

    @Test
    void pointsStayWithinTheRoundsRangeAndOnlyAFinishEarnsThem() {
        assertThrows(IllegalArgumentException.class,
                () -> new AttemptClosing(1, AttemptStatus.VERIFIED_FINISHED, -1));
        assertThrows(IllegalArgumentException.class,
                () -> new AttemptClosing(1, AttemptStatus.VERIFIED_FINISHED, 1001));
        assertThrows(IllegalArgumentException.class, () -> new AttemptClosing(1, AttemptStatus.TIMEOUT, 10));
        assertThrows(IllegalArgumentException.class, () -> new AttemptClosing(1, AttemptStatus.ENDED_BY_HOST, 10));
    }

    @Test
    void theParticipantIdIsPositive() {
        assertThrows(IllegalArgumentException.class, () -> new AttemptClosing(0, AttemptStatus.TIMEOUT, 0));
    }
}
