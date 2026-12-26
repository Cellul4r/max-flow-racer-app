package io.github.cellul4r.max_flow_racer.livesession.domain.player;

import java.util.Base64;
import java.util.random.RandomGenerator;

/**
 * Draws 32 random bytes and writes them as base64url without padding.
 * Production passes a {@code SecureRandom}, so a token cannot be guessed.
 */
public final class RandomSeatTokenGenerator implements SeatTokenGenerator {
    private static final int BYTES = 32;
    private static final Base64.Encoder BASE64URL = Base64.getUrlEncoder().withoutPadding();

    private final RandomGenerator random;

    public RandomSeatTokenGenerator(RandomGenerator random) {
        if (random == null) {
            throw new IllegalArgumentException("Random source must not be null");
        }
        this.random = random;
    }

    @Override
    public SeatToken next() {
        byte[] bytes = new byte[BYTES];
        random.nextBytes(bytes);
        return new SeatToken(BASE64URL.encodeToString(bytes));
    }
}
