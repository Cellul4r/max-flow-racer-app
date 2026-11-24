package io.github.cellul4r.max_flow_racer.problem.application;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProblemSeedGeneratorTest {

    @Test
    void rejectsNullRandomSource() {
        assertThrows(IllegalArgumentException.class, () -> new ProblemSeedGenerator(null));
    }

    @ParameterizedTest
    @ValueSource(longs = {Long.MIN_VALUE, -1, 0, 42, Long.MAX_VALUE})
    void returnsTheSourceValueUnchangedAcrossTheSignedRange(long seed) {
        ProblemSeedGenerator seedGenerator = new ProblemSeedGenerator(() -> seed);

        assertEquals(seed, seedGenerator.nextSeed());
    }
}
