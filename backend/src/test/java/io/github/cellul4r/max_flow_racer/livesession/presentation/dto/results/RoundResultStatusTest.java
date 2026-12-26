package io.github.cellul4r.max_flow_racer.livesession.presentation.dto.results;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;

class RoundResultStatusTest {

    @Test
    void eachClosedAttemptStatusHasAResultStatus() {
        assertEquals(RoundResultStatus.FINISHED, RoundResultStatus.from(AttemptStatus.VERIFIED_FINISHED));
        assertEquals(RoundResultStatus.TIMEOUT, RoundResultStatus.from(AttemptStatus.TIMEOUT));
        assertEquals(RoundResultStatus.ENDED_BY_HOST, RoundResultStatus.from(AttemptStatus.ENDED_BY_HOST));
    }

    /** LS-6d: on a running round's live board, a player still solving is racing. */
    @Test
    void anAttemptStillSolvingIsRacing() {
        assertEquals(RoundResultStatus.RACING, RoundResultStatus.from(AttemptStatus.SOLVING));
    }
}
