package io.github.cellul4r.max_flow_racer.livesession.domain.game;

import java.util.random.RandomGenerator;

/**
 * Draws a uniformly random PIN from 000000 to 999999. Production passes a
 * {@code SecureRandom}, so the next code cannot be predicted from earlier ones.
 */
public final class RandomJoinCodeGenerator implements JoinCodeGenerator {
    private static final int COUNT = 1_000_000;

    private final RandomGenerator random;

    public RandomJoinCodeGenerator(RandomGenerator random) {
        if (random == null) {
            throw new IllegalArgumentException("Random source must not be null");
        }
        this.random = random;
    }

    @Override
    public JoinCode next() {
        return new JoinCode("%06d".formatted(random.nextInt(COUNT)));
    }
}
