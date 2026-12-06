package io.github.cellul4r.max_flow_racer.gameplay.application.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * One player's attempt in one round is found by this pair. Named fields keep
 * the two numbers from being passed the wrong way round.
 */
class AttemptKeyTest {

    @Test
    void comparesByRoundAndPlayer() {
        assertEquals(new AttemptKey(3, 7), new AttemptKey(3, 7));
        assertNotEquals(new AttemptKey(3, 7), new AttemptKey(7, 3));
        assertEquals(3, new AttemptKey(3, 7).roundId());
        assertEquals(7, new AttemptKey(3, 7).participantId());
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1, Long.MIN_VALUE })
    void rejectsANonPositiveRoundOrPlayer(long invalidId) {
        assertThrows(IllegalArgumentException.class, () -> new AttemptKey(invalidId, 7));
        assertThrows(IllegalArgumentException.class, () -> new AttemptKey(3, invalidId));
    }
}
