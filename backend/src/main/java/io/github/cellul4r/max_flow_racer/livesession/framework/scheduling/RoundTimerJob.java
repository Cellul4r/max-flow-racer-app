package io.github.cellul4r.max_flow_racer.livesession.framework.scheduling;

import org.springframework.scheduling.annotation.Scheduled;

import io.github.cellul4r.max_flow_racer.livesession.application.CloseDueRoundsUseCase;

/**
 * The deadline job (FR-043, FR-045): about once a second it ends the rounds
 * whose deadline has passed and saves ACTIVE for the rounds whose countdown
 * is over. It only calls {@link CloseDueRoundsUseCase}, which tests call
 * directly with a fixed clock.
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

    public RoundTimerJob(CloseDueRoundsUseCase closeDueRounds) {
        if (closeDueRounds == null) {
            throw new IllegalArgumentException("Close due rounds use case must not be null");
        }
        this.closeDueRounds = closeDueRounds;
    }

    @Scheduled(fixedDelayString = "${max-flow-racer.round-timer.interval:1s}",
            initialDelayString = "${max-flow-racer.round-timer.interval:1s}")
    public void tick() {
        closeDueRounds.execute();
    }
}
