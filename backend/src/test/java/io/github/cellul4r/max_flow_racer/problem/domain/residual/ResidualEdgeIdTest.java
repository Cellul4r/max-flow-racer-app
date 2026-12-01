package io.github.cellul4r.max_flow_racer.problem.domain.residual;

import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ResidualEdgeIdTest {

    @ParameterizedTest
    @EnumSource(ResidualDirection.class)
    void acceptsAndPreservesEdgeIdAndDirection(ResidualDirection direction) {
        EdgeId edgeId = new EdgeId(Long.MAX_VALUE);

        ResidualEdgeId residualEdgeId = new ResidualEdgeId(edgeId, direction);

        assertAll(
                () -> assertEquals(edgeId, residualEdgeId.edgeId()),
                () -> assertEquals(direction, residualEdgeId.direction()));
    }

    @Test
    void rejectsNullEdgeId() {
        assertThrows(IllegalArgumentException.class,
                () -> new ResidualEdgeId(null, ResidualDirection.FORWARD));
    }

    @Test
    void rejectsNullDirection() {
        assertThrows(IllegalArgumentException.class,
                () -> new ResidualEdgeId(new EdgeId(1), null));
    }

    @Test
    void equalEdgeIdentifiersAndDirectionsHaveEqualIdentitiesAndHashCodes() {
        ResidualEdgeId first = new ResidualEdgeId(new EdgeId(1), ResidualDirection.FORWARD);
        ResidualEdgeId second = new ResidualEdgeId(new EdgeId(1), ResidualDirection.FORWARD);

        assertAll(
                () -> assertEquals(first, second),
                () -> assertEquals(first.hashCode(), second.hashCode()));
    }

    @Test
    void differentDirectionsOfSameEdgeHaveDifferentIdentities() {
        EdgeId edgeId = new EdgeId(1);
        ResidualEdgeId forward = new ResidualEdgeId(edgeId, ResidualDirection.FORWARD);
        ResidualEdgeId backward = new ResidualEdgeId(edgeId, ResidualDirection.BACKWARD);

        assertNotEquals(forward, backward);
    }

    @Test
    void differentEdgesWithSameDirectionHaveDifferentIdentities() {
        ResidualEdgeId first = new ResidualEdgeId(new EdgeId(1), ResidualDirection.FORWARD);
        ResidualEdgeId second = new ResidualEdgeId(new EdgeId(2), ResidualDirection.FORWARD);

        assertNotEquals(first, second);
    }

    @Test
    void oppositeOfAForwardEdgeIsTheBackwardEdgeOfTheSameEdgeAndViceVersa() {
        EdgeId edgeId = new EdgeId(7);
        ResidualEdgeId forward = new ResidualEdgeId(edgeId, ResidualDirection.FORWARD);
        ResidualEdgeId backward = new ResidualEdgeId(edgeId, ResidualDirection.BACKWARD);

        assertAll(
                () -> assertEquals(backward, forward.opposite()),
                () -> assertEquals(forward, backward.opposite()),
                () -> assertEquals(forward, forward.opposite().opposite()));
    }
}
