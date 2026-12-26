package io.github.cellul4r.max_flow_racer.livesession.framework.scheduling;

import io.github.cellul4r.max_flow_racer.livesession.application.host.CloseAbandonedGamesUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.host.CloseIdleGamesUseCase;
import org.springframework.scheduling.annotation.Scheduled;

import io.github.cellul4r.max_flow_racer.livesession.application.round.CloseDueRoundsUseCase;

/**
 * The deadline job (FR-043, FR-045): about once a second it ends the rounds
 * whose deadline has passed and saves ACTIVE for the rounds whose countdown
 * is over. Then it tells players of hosts who have been away for 2 minutes
 * and closes games whose host never came back (LS-7d, FR-106 to FR-109), and
 * last it closes forgotten games, where no round has started for 8 hours
 * (LS-8c). It only calls {@link CloseDueRoundsUseCase},
 * {@link CloseAbandonedGamesUseCase}, and {@link CloseIdleGamesUseCase}, in
 * that order, so a round that ran out is announced before its game closes.
 * Tests call them directly.
 *
 * <p>Deadlines are stored with the rounds, so nothing is lost on a restart:
 * the first tick closes rounds that ran out while the server was down. Every
 * replica may run it; ending a round locks it, so a round never ends twice.
 * Players never wait for a tick: their actions are judged by the round's
 * times. A fixed delay means a slow tick is never overtaken by the next one.
 * {@code max-flow-racer.round-timer.interval} sets the delay (default 1s).
 */
public class RoundTimerJob {

    private final CloseDueRoundsUseCase closeDueRounds;
    private final CloseAbandonedGamesUseCase closeAbandonedGames;
    private final boolean closesAbandonedGames;
    private final CloseIdleGamesUseCase closeIdleGames;

    public RoundTimerJob(CloseDueRoundsUseCase closeDueRounds, CloseAbandonedGamesUseCase closeAbandonedGames,
            boolean closesAbandonedGames, CloseIdleGamesUseCase closeIdleGames) {
        if (closeDueRounds == null || closeAbandonedGames == null || closeIdleGames == null) {
            throw new IllegalArgumentException("The deadline job's use cases must not be null");
        }
        this.closeDueRounds = closeDueRounds;
        this.closeAbandonedGames = closeAbandonedGames;
        this.closesAbandonedGames = closesAbandonedGames;
        this.closeIdleGames = closeIdleGames;
    }

    @Scheduled(fixedDelayString = "${max-flow-racer.round-timer.interval:1s}",
            initialDelayString = "${max-flow-racer.round-timer.interval:1s}")
    public void tick() {
        closeDueRounds.execute();
        if (closesAbandonedGames) {
            closeAbandonedGames.execute();
        }
        closeIdleGames.execute();
    }
}
