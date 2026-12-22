package io.github.cellul4r.max_flow_racer.livesession.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.security.SecureRandom;
import java.util.random.RandomGenerator;

import org.junit.jupiter.api.Test;

class RandomSeatTokenGeneratorTest {

    /** 32 random bytes become 43 base64url characters without padding. */
    @Test
    void turnsThirtyTwoRandomBytesIntoABase64UrlToken() {
        var generator = new RandomSeatTokenGenerator(bytesCounting());

        assertEquals(new SeatToken(SeatTokenTest.TOKEN), generator.next());
    }

    @Test
    void drawsADifferentTokenEachTime() {
        var generator = new RandomSeatTokenGenerator(new SecureRandom());

        assertNotEquals(generator.next(), generator.next());
    }

    @Test
    void rejectsAMissingRandomSource() {
        assertThrows(IllegalArgumentException.class, () -> new RandomSeatTokenGenerator(null));
    }

    /** Fills a 32-byte array with 0, 1, ..., 31 and fails on any other kind of draw. */
    private static RandomGenerator bytesCounting() {
        return new RandomGenerator() {
            @Override
            public void nextBytes(byte[] bytes) {
                assertEquals(32, bytes.length);
                for (int i = 0; i < bytes.length; i++) {
                    bytes[i] = (byte) i;
                }
            }

            @Override
            public long nextLong() {
                throw new UnsupportedOperationException("Only nextBytes is expected");
            }
        };
    }
}
