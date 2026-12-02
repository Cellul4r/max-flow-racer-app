package io.github.cellul4r.max_flow_racer.livesession.domain;

import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/** Round numbering and time limits are checked by the RoundSchedule that holds the round. */
class SessionRoundTest {

    @Test
    void rejectsANonPositiveProblemOrAMissingState() {
        assertThrows(IllegalArgumentException.class, () -> new SessionRound(1, 0, 5, RoundState.PENDING));
        assertThrows(IllegalArgumentException.class, () -> new SessionRound(1, -1, 5, RoundState.PENDING));
        assertThrows(IllegalArgumentException.class, () -> new SessionRound(1, 41, 5, null));
    }
}
