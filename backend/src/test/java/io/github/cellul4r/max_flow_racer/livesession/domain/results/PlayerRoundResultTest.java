package io.github.cellul4r.max_flow_racer.livesession.domain.results;

import static io.github.cellul4r.max_flow_racer.livesession.domain.LiveSessionDomainFixtures.WHISTLE;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;

class PlayerRoundResultTest {

    @Test
    void aFinisherEarnsUpToTheMostPoints() {
        assertTrue(new PlayerRoundResult(7, AttemptStatus.VERIFIED_FINISHED, 1000, Optional.of(WHISTLE), 0, 1)
                .finished());
        assertDoesNotThrow(() -> new PlayerRoundResult(7, AttemptStatus.VERIFIED_FINISHED, 0, Optional.of(WHISTLE), 0, 3));
        assertThrows(IllegalArgumentException.class,
                () -> new PlayerRoundResult(7, AttemptStatus.VERIFIED_FINISHED, 1001, Optional.of(WHISTLE), 0, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new PlayerRoundResult(7, AttemptStatus.VERIFIED_FINISHED, -1, Optional.of(WHISTLE), 0, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new PlayerRoundResult(7, AttemptStatus.VERIFIED_FINISHED, 500, Optional.empty(), 0, 1));
    }

    @Test
    void anUnfinishedPlayerHasNoPointsAndNoFinishTime() {
        assertFalse(new PlayerRoundResult(7, AttemptStatus.TIMEOUT, 0, Optional.empty(), 0, 2).finished());
        assertThrows(IllegalArgumentException.class,
                () -> new PlayerRoundResult(7, AttemptStatus.ENDED_BY_HOST, 10, Optional.empty(), 0, 2));
        assertThrows(IllegalArgumentException.class,
                () -> new PlayerRoundResult(7, AttemptStatus.TIMEOUT, 0, Optional.of(WHISTLE), 0, 2));
    }

    /** LS-6d: on a running round's live board, a player still racing has no points and no finish yet. */
    @Test
    void aPlayerStillRacingHasNoPointsAndNoFinishTime() {
        assertFalse(new PlayerRoundResult(7, AttemptStatus.SOLVING, 0, Optional.empty(), 1, 3).finished());
        assertThrows(IllegalArgumentException.class,
                () -> new PlayerRoundResult(7, AttemptStatus.SOLVING, 10, Optional.empty(), 0, 3));
        assertThrows(IllegalArgumentException.class,
                () -> new PlayerRoundResult(7, AttemptStatus.SOLVING, 0, Optional.of(WHISTLE), 0, 3));
    }

    @Test
    void badValuesAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new PlayerRoundResult(0, AttemptStatus.TIMEOUT, 0, Optional.empty(), 0, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new PlayerRoundResult(7, null, 0, Optional.empty(), 0, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new PlayerRoundResult(7, AttemptStatus.TIMEOUT, 0, null, 0, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new PlayerRoundResult(7, AttemptStatus.TIMEOUT, 0, Optional.empty(), 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new PlayerRoundResult(7, AttemptStatus.TIMEOUT, 0, Optional.empty(), -1, 1));
    }
}
