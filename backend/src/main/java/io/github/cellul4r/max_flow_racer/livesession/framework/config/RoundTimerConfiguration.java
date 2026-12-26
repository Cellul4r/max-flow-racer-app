package io.github.cellul4r.max_flow_racer.livesession.framework.config;

import io.github.cellul4r.max_flow_racer.livesession.application.host.CloseAbandonedGamesUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.host.CloseIdleGamesUseCase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import io.github.cellul4r.max_flow_racer.livesession.application.round.CloseDueRoundsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.framework.scheduling.RoundTimerJob;

/**
 * Runs the deadline job ({@link RoundTimerJob}) unless
 * {@code max-flow-racer.round-timer.enabled} is false. The full-context tests
 * switch it off, so no background tick changes their rounds; they call
 * {@link CloseDueRoundsUseCase} themselves. A deployment must keep at least
 * one replica running, or nothing ends rounds on time (owner, 2026-12-07).
 *
 * <p>{@code max-flow-racer.close-abandoned-games.enabled=false} keeps the job
 * but leaves games whose host is away open and unannounced (LS-7d), for
 * playing without a host page, such as only through Swagger. Games nobody has
 * played for 8 hours still close (LS-8c).
 */
@Configuration
@EnableScheduling
@ConditionalOnBooleanProperty(name = "max-flow-racer.round-timer.enabled", matchIfMissing = true)
public class RoundTimerConfiguration {

    @Bean
    RoundTimerJob roundTimerJob(CloseDueRoundsUseCase closeDueRounds, CloseAbandonedGamesUseCase closeAbandonedGames,
            @Value("${max-flow-racer.close-abandoned-games.enabled:true}") boolean closesAbandonedGames,
            CloseIdleGamesUseCase closeIdleGames) {
        return new RoundTimerJob(closeDueRounds, closeAbandonedGames, closesAbandonedGames, closeIdleGames);
    }
}
