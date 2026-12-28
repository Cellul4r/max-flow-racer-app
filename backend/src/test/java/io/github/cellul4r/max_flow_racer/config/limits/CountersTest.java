package io.github.cellul4r.max_flow_racer.config.limits;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.bucket4j.Bucket;
import io.github.cellul4r.max_flow_racer.shared.limits.Limit;
import io.github.cellul4r.max_flow_racer.support.PretendTime;

/** Everyone has a bucket of their own for each kind of action (SEC-4). */
class CountersTest {
    private static final Limit THREE = new Limit(3, 1, Duration.ofMinutes(1));

    private final Counters counters = new Counters(
            Map.of(CountedFor.ADDRESS, 100, CountedFor.PLAYER, 20, CountedFor.HOST, 20), new PretendTime());

    @Test
    void countsTogetherWhatOneVisitorDoes() {
        bucket("wrong PINs", "ann").tryConsume(2);

        assertEquals(1, bucket("wrong PINs", "ann").getAvailableTokens());
    }

    @Test
    void oneVisitorNeverSlowsDownAnother() {
        bucket("wrong PINs", "ann").tryConsume(3);

        assertEquals(3, bucket("wrong PINs", "ben").getAvailableTokens());
    }

    @Test
    void oneKindOfActionNeverSlowsDownAnother() {
        bucket("wrong PINs", "ann").tryConsume(3);

        assertEquals(3, bucket("joining", "ann").getAvailableTokens());
    }

    /** An attacker with a million addresses must not fill the memory. */
    @Test
    void keepsOnlySoManyAndForgetsTheRest() {
        for (int i = 0; i < 10_000; i++) {
            bucket("wrong PINs", "visitor " + i).tryConsume(1);
        }

        assertTrue(counters.kept() <= 100, counters.kept() + " are kept");
    }

    /** Seats are easy to make up, addresses are not. */
    @Test
    void manyPlayersNeverPushOutAnAddress() {
        for (int i = 0; i < 100; i++) {
            bucket("wrong PINs", "visitor " + i).tryConsume(3);
        }

        for (int i = 0; i < 100_000; i++) {
            counters.bucket(CountedFor.PLAYER, "playing", THREE, "player " + i).tryConsume(1);
        }

        assertTrue(counters.kept() <= 120, counters.kept() + " are kept");
        for (int i = 0; i < 100; i++) {
            assertEquals(0, bucket("wrong PINs", "visitor " + i).getAvailableTokens());
        }
    }

    /** An account's number could look like something else that is counted. */
    @Test
    void aHostAndAPlayerAreNeverMixedUp() {
        counters.bucket(CountedFor.PLAYER, "playing", THREE, "7").tryConsume(3);

        assertEquals(3, counters.bucket(CountedFor.HOST, "playing", THREE, "7").getAvailableTokens());
    }

    private Bucket bucket(String action, String visitor) {
        return counters.bucket(CountedFor.ADDRESS, action, THREE, visitor);
    }
}
