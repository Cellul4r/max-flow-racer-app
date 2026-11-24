package io.github.cellul4r.max_flow_racer.problem.application;

import java.util.random.RandomGenerator;

/**
 * Chooses the requested seed for a newly generated problem. The random source
 * is injected so callers decide its quality and tests can fix the seed.
 */
public final class ProblemSeedGenerator {
    private final RandomGenerator random;

    public ProblemSeedGenerator(RandomGenerator random) {
        if (random == null) {
            throw new IllegalArgumentException("Random source must not be null");
        }
        this.random = random;
    }

    /** Returns a seed from the full signed {@code long} range. */
    public long nextSeed() {
        return random.nextLong();
    }
}
