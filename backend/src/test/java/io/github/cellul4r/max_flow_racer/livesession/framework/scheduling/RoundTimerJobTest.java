package io.github.cellul4r.max_flow_racer.livesession.framework.scheduling;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import io.github.cellul4r.max_flow_racer.livesession.application.host.CloseAbandonedGamesUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.host.CloseIdleGamesUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.round.CloseDueRoundsUseCase;

class RoundTimerJobTest {
    private final CloseDueRoundsUseCase closeDueRounds = mock(CloseDueRoundsUseCase.class);
    private final CloseAbandonedGamesUseCase closeAbandonedGames = mock(CloseAbandonedGamesUseCase.class);
    private final CloseIdleGamesUseCase closeIdleGames = mock(CloseIdleGamesUseCase.class);

    @Test
    void eachTickEndsTheDueRoundsAndThenClosesTheAbandonedAndTheForgottenGames() {
        job(true).tick();

        InOrder order = inOrder(closeDueRounds, closeAbandonedGames, closeIdleGames);
        order.verify(closeDueRounds).execute();
        order.verify(closeAbandonedGames).execute();
        order.verify(closeIdleGames).execute();
    }

    /** The switch is for playing without a host page; nobody plays a game that waits for 8 hours. */
    @Test
    void onlyAbandonedGamesStayOpenWhenClosingThemIsOff() {
        job(false).tick();

        verify(closeDueRounds).execute();
        verifyNoInteractions(closeAbandonedGames);
        verify(closeIdleGames).execute();
    }

    @Test
    void needsItsUseCases() {
        assertThrows(IllegalArgumentException.class,
                () -> new RoundTimerJob(null, closeAbandonedGames, true, closeIdleGames));
        assertThrows(IllegalArgumentException.class,
                () -> new RoundTimerJob(closeDueRounds, null, true, closeIdleGames));
        assertThrows(IllegalArgumentException.class,
                () -> new RoundTimerJob(closeDueRounds, closeAbandonedGames, true, null));
    }

    private RoundTimerJob job(boolean closesAbandonedGames) {
        return new RoundTimerJob(closeDueRounds, closeAbandonedGames, closesAbandonedGames, closeIdleGames);
    }
}
