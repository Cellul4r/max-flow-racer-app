package io.github.cellul4r.max_flow_racer.livesession.framework.scheduling;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import io.github.cellul4r.max_flow_racer.livesession.application.host.CloseAbandonedGamesUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.round.CloseDueRoundsUseCase;

class RoundTimerJobTest {
    private final CloseDueRoundsUseCase closeDueRounds = mock(CloseDueRoundsUseCase.class);
    private final CloseAbandonedGamesUseCase closeAbandonedGames = mock(CloseAbandonedGamesUseCase.class);

    @Test
    void eachTickEndsTheDueRoundsAndThenClosesTheAbandonedGames() {
        new RoundTimerJob(closeDueRounds, closeAbandonedGames, true).tick();

        InOrder order = inOrder(closeDueRounds, closeAbandonedGames);
        order.verify(closeDueRounds).execute();
        order.verify(closeAbandonedGames).execute();
    }

    @Test
    void abandonedGamesStayOpenWhenClosingIsOff() {
        new RoundTimerJob(closeDueRounds, closeAbandonedGames, false).tick();

        verify(closeDueRounds).execute();
        verifyNoInteractions(closeAbandonedGames);
    }

    @Test
    void needsItsUseCases() {
        assertThrows(IllegalArgumentException.class, () -> new RoundTimerJob(null, closeAbandonedGames, true));
        assertThrows(IllegalArgumentException.class, () -> new RoundTimerJob(closeDueRounds, null, true));
    }
}
