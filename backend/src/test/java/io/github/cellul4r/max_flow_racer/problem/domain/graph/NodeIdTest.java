package io.github.cellul4r.max_flow_racer.problem.domain.graph;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NodeIdTest {

    @ParameterizedTest
    @ValueSource(longs = {1, 42, 9_007_199_254_740_993L, Long.MAX_VALUE})
    void acceptsAndPreservesPositiveValues(long value) {
        assertEquals(value, new NodeId(value).value());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, Long.MIN_VALUE})
    void rejectsNonPositiveValues(long value) {
        assertThrows(IllegalArgumentException.class, () -> new NodeId(value));
    }

    @Test
    void equalValuesHaveEqualIdentityAndHashCodes() {
        NodeId first = new NodeId(42);
        NodeId second = new NodeId(42);
        assertAll(
                () -> assertEquals(first, second),
                () -> assertEquals(first.hashCode(), second.hashCode()));
    }

    @Test
    void distinguishesAdjacentLargeValues() {
        assertNotEquals(new NodeId(9_007_199_254_740_992L), new NodeId(9_007_199_254_740_993L));
    }
}
