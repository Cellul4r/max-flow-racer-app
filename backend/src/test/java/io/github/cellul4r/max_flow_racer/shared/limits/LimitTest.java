package io.github.cellul4r.max_flow_racer.shared.limits;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.bucket4j.Bucket;
import io.github.cellul4r.max_flow_racer.support.PretendTime;

/** How often something may happen (SEC-4), with a pretend clock. */
class LimitTest {
    private static final Limit WRONG_PINS = new Limit(125, 10, Duration.ofMinutes(1));

    private final PretendTime time = new PretendTime();
    private final Bucket bucket = WRONG_PINS.newBucket(time);

    @Test
    void allowsSoManyAtOnceAndNotOneMore() {
        assertEquals(125, takeAllThereAre());
        assertFalse(bucket.tryConsume(1));
    }

    /** 10 a minute is one every 6 seconds, and not 10 together after a minute. */
    @Test
    void thenAllowsOneAfterTheOther() {
        takeAllThereAre();
        assertEquals(Duration.ofSeconds(6), Duration.ofNanos(
                bucket.tryConsumeAndReturnRemaining(1).getNanosToWaitForRefill()));

        time.forward(Duration.ofMillis(5_999));
        assertFalse(bucket.tryConsume(1));
        time.forward(Duration.ofMillis(1));
        assertTrue(bucket.tryConsume(1));
        assertFalse(bucket.tryConsume(1));
    }

    @Test
    void aLongRestNeverSavesUpMoreThanAtTheStart() {
        takeAllThereAre();
        time.forward(Duration.ofDays(30));

        assertEquals(125, takeAllThereAre());
    }

    @ParameterizedTest
    @CsvSource({"0, 10, PT1M", "125, 0, PT1M", "125, 10, PT0S", "125, 10, PT-1M", "125, 10,"})
    void aLimitThatWouldStopEveryoneIsAMistake(int atOnce, int more, Duration every) {
        assertThrows(IllegalArgumentException.class, () -> new Limit(atOnce, more, every));
    }

    private int takeAllThereAre() {
        int taken = 0;
        while (bucket.tryConsume(1)) {
            taken++;
        }
        return taken;
    }
}
