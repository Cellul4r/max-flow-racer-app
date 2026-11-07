package io.github.cellul4r.max_flow_racer.problem.domain.graph;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EdgeIdTest {

    @ParameterizedTest
    @ValueSource(longs = {1, 42, 9_007_199_254_740_993L, Long.MAX_VALUE})
    void acceptsAndPreservesPositiveValues(long value) {
        assertEquals(value, new EdgeId(value).value());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, Long.MIN_VALUE})
    void rejectsNonPositiveValues(long value) {
        assertThrows(IllegalArgumentException.class, () -> new EdgeId(value));
    }

    @Test
    void equalValuesHaveEqualIdentityAndHashCodes() {
        EdgeId first = new EdgeId(42);
        EdgeId second = new EdgeId(42);
        assertAll(
                () -> assertEquals(first, second),
                () -> assertEquals(first.hashCode(), second.hashCode()));
    }

    @Test
    void distinguishesAdjacentLargeValues() {
        assertNotEquals(new EdgeId(9_007_199_254_740_992L), new EdgeId(9_007_199_254_740_993L));
    }
}
