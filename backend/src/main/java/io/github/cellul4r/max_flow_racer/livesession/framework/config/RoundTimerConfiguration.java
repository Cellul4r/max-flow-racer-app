package io.github.cellul4r.max_flow_racer.livesession.framework.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import io.github.cellul4r.max_flow_racer.livesession.application.CloseDueRoundsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.framework.scheduling.RoundTimerJob;

/**
 * Runs the deadline job ({@link RoundTimerJob}) unless
 * {@code max-flow-racer.round-timer.enabled} is false. The full-context tests
 * switch it off, so no background tick changes their rounds; they call
 * {@link CloseDueRoundsUseCase} themselves. A deployment must keep at least
 * one replica running, or nothing ends rounds on time (owner, 2026-12-07).
 */
@Configuration
@EnableScheduling
@ConditionalOnBooleanProperty(name = "max-flow-racer.round-timer.enabled", matchIfMissing = true)
public class RoundTimerConfiguration {

    @Bean
    RoundTimerJob roundTimerJob(CloseDueRoundsUseCase closeDueRounds) {
        return new RoundTimerJob(closeDueRounds);
    }
}
