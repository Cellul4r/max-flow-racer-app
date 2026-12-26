package io.github.cellul4r.max_flow_racer.livesession.framework.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import io.github.cellul4r.max_flow_racer.livesession.application.host.CheckHostLoginsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.framework.scheduling.HostLoginsJob;

/**
 * Runs {@link HostLoginsJob}. The switch of the round timer
 * ({@link RoundTimerConfiguration}) switches this job off too, so the
 * full-context tests have no background ticks.
 */
@Configuration
@EnableScheduling
@ConditionalOnBooleanProperty(name = "max-flow-racer.round-timer.enabled", matchIfMissing = true)
public class HostLoginsJobConfiguration {

    @Bean
    HostLoginsJob hostLoginsJob(CheckHostLoginsUseCase checkHostLogins) {
        return new HostLoginsJob(checkHostLogins);
    }
}
