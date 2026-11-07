package io.github.cellul4r.max_flow_racer.problem.domain.residual;

import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ResidualEdgeTest {

    private final EdgeId originalEdgeId = new EdgeId(1);
    private final ResidualEdgeId id = new ResidualEdgeId(originalEdgeId, ResidualDirection.FORWARD);
    private final NodeId from = new NodeId(1);
    private final NodeId to = new NodeId(2);

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 5, Integer.MAX_VALUE})
    void acceptsNonNegativeCapacityAndPreservesAllValues(int capacity) {
        ResidualEdge edge = new ResidualEdge(id, from, to, capacity);

        assertAll(
                () -> assertEquals(id, edge.id()),
                () -> assertEquals(from, edge.from()),
                () -> assertEquals(to, edge.to()),
                () -> assertEquals(capacity, edge.capacity()));
    }

    @Test
    void acceptsBackwardEdgeWithZeroCapacityAndReversedEndpoints() {
        ResidualEdgeId backwardId = new ResidualEdgeId(originalEdgeId, ResidualDirection.BACKWARD);

        ResidualEdge edge = new ResidualEdge(backwardId, to, from, 0);

        assertAll(
                () -> assertEquals(backwardId, edge.id()),
                () -> assertEquals(to, edge.from()),
                () -> assertEquals(from, edge.to()),
                () -> assertEquals(0, edge.capacity()));
    }

    @Test
    void rejectsNullId() {
        assertThrows(IllegalArgumentException.class,
                () -> new ResidualEdge(null, from, to, 0));
    }

    @Test
    void rejectsNullFrom() {
        assertThrows(IllegalArgumentException.class,
                () -> new ResidualEdge(id, null, to, 0));
    }

    @Test
    void rejectsNullTo() {
        assertThrows(IllegalArgumentException.class,
                () -> new ResidualEdge(id, from, null, 0));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, Integer.MIN_VALUE})
    void rejectsNegativeCapacity(int capacity) {
        assertThrows(IllegalArgumentException.class,
                () -> new ResidualEdge(id, from, to, capacity));
    }
}
