package io.github.cellul4r.max_flow_racer.livesession.domain.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Random;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RandomJoinCodeGeneratorTest {

    /** The generator asks for one number below 1,000,000 and pads it to 6 digits. */
    @ParameterizedTest
    @CsvSource({ "0, 000000", "12345, 012345", "482915, 482915", "999999, 999999" })
    void turnsTheRandomNumberIntoAPinFrom000000To999999(int drawn, String expected) {
        var generator = new RandomJoinCodeGenerator(drawing(drawn));

        assertEquals(new JoinCode(expected), generator.next());
    }

    @Test
    void usesOnlyTheGivenRandomSource() {
        var first = new RandomJoinCodeGenerator(new Random(42));
        var second = new RandomJoinCodeGenerator(new Random(42));

        assertEquals(Stream.generate(first::next).limit(5).toList(),
                Stream.generate(second::next).limit(5).toList());
    }

    @Test
    void rejectsAMissingRandomSource() {
        assertThrows(IllegalArgumentException.class, () -> new RandomJoinCodeGenerator(null));
    }

    /** Returns {@code value} for a draw below 1,000,000 and fails on any other kind of draw. */
    private static RandomGenerator drawing(int value) {
        return new RandomGenerator() {
            @Override
            public int nextInt(int bound) {
                assertEquals(1_000_000, bound);
                return value;
            }

            @Override
            public long nextLong() {
                throw new UnsupportedOperationException("Only nextInt(bound) is expected");
            }
        };
    }
}
