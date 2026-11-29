package io.github.cellul4r.max_flow_racer.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/**
 * PostgreSQL timestamptz keeps microseconds. Times the application creates
 * must already have that precision, or a create/update response would report
 * a timestamp that differs from what a later read returns.
 */
class ClockConfigurationTest {

    private final Clock clock = new ClockConfiguration().clock();

    @RepeatedTest(20)
    void producesTimesWithAtMostMicrosecondPrecision() {
        Instant now = clock.instant();

        assertEquals(0, now.getNano() % 1_000, () -> "Sub-microsecond digits in " + now);
    }

    @Test
    void usesUtcAndFollowsTheSystemTime() {
        Instant before = Instant.now().minusMillis(1);
        Instant now = clock.instant();

        assertEquals(ZoneOffset.UTC, clock.getZone());
        assertTrue(!now.isBefore(before) && !now.isAfter(Instant.now().plusMillis(1)), () -> "Unexpected " + now);
    }
}
