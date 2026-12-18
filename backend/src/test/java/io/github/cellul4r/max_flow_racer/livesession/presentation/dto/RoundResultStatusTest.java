package io.github.cellul4r.max_flow_racer.livesession.presentation.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;

class RoundResultStatusTest {

    @Test
    void eachClosedAttemptStatusHasAResultStatus() {
        assertEquals(RoundResultStatus.FINISHED, RoundResultStatus.from(AttemptStatus.VERIFIED_FINISHED));
        assertEquals(RoundResultStatus.TIMEOUT, RoundResultStatus.from(AttemptStatus.TIMEOUT));
        assertEquals(RoundResultStatus.ENDED_BY_HOST, RoundResultStatus.from(AttemptStatus.ENDED_BY_HOST));
    }

    @Test
    void anAttemptStillSolvingHasNoResult() {
        assertThrows(IllegalArgumentException.class, () -> RoundResultStatus.from(AttemptStatus.SOLVING));
    }
}
