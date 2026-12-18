package io.github.cellul4r.max_flow_racer.livesession.framework.scheduling;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.livesession.application.CloseDueRoundsUseCase;

class RoundTimerJobTest {

    @Test
    void eachTickClosesTheDueRounds() {
        CloseDueRoundsUseCase closeDueRounds = mock(CloseDueRoundsUseCase.class);

        new RoundTimerJob(closeDueRounds).tick();

        verify(closeDueRounds).execute();
    }

    @Test
    void needsItsUseCase() {
        assertThrows(IllegalArgumentException.class, () -> new RoundTimerJob(null));
    }
}
