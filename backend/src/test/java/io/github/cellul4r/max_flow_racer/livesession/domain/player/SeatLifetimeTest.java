package io.github.cellul4r.max_flow_racer.livesession.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;

/** LS-7e: a finished game's seats work for one more hour. */
class SeatLifetimeTest {

    @Test
    void aFinishedGamesSeatsWorkOnlyIfItEndedWithinTheLastHour() {
        assertEquals(Instant.parse("2026-12-22T09:30:00Z"),
                SeatLifetime.endedAfter(Instant.parse("2026-12-22T10:30:00Z")));
    }

    @Test
    void needsATime() {
        assertThrows(IllegalArgumentException.class, () -> SeatLifetime.endedAfter(null));
    }
}
