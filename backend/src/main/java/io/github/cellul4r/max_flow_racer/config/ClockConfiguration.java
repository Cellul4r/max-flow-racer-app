package io.github.cellul4r.max_flow_racer.config;

import java.time.Clock;
import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Application-wide time source; use cases take a Clock so tests can fix time. */
@Configuration
public class ClockConfiguration {

    /**
     * Ticks in whole microseconds, the precision of PostgreSQL timestamptz, so a
     * timestamp returned by a create or update equals what later reads return.
     */
    @Bean
    public Clock clock() {
        return Clock.tick(Clock.systemUTC(), Duration.ofNanos(1_000));
    }
}
