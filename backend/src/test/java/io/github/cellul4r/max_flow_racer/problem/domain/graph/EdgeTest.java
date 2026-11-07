package io.github.cellul4r.max_flow_racer.problem.domain.graph;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EdgeTest {

    private final EdgeId id = new EdgeId(1);
    private final NodeId from = new NodeId(1);
    private final NodeId to = new NodeId(2);

    @ParameterizedTest
    @ValueSource(ints = {1, 5, Integer.MAX_VALUE})
    void acceptsPositiveCapacityAndPreservesAllValues(int capacity) {
        Edge edge = new Edge(id, from, to, capacity);

        assertAll(
                () -> assertEquals(id, edge.id()),
                () -> assertEquals(from, edge.from()),
                () -> assertEquals(to, edge.to()),
                () -> assertEquals(capacity, edge.capacity()));
    }

    @Test
    void rejectsNullId() {
        assertThrows(IllegalArgumentException.class,
                () -> new Edge(null, from, to, 5));
    }

    @Test
    void rejectsNullFrom() {
        assertThrows(IllegalArgumentException.class,
                () -> new Edge(id, null, to, 5));
    }

    @Test
    void rejectsNullTo() {
        assertThrows(IllegalArgumentException.class,
                () -> new Edge(id, from, null, 5));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    void rejectsNonPositiveCapacity(int capacity) {
        assertThrows(IllegalArgumentException.class,
                () -> new Edge(id, from, to, capacity));
    }
}
