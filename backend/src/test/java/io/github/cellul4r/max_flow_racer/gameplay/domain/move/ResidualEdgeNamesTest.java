package io.github.cellul4r.max_flow_racer.gameplay.domain.move;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdge;

class ResidualEdgeNamesTest {
    private final ResidualEdgeIndex index = new ResidualEdgeIndex(network());
    private final ResidualEdgeNames names = new ResidualEdgeNames(network(), index);

    @Test
    void indexFindsForwardAndBackwardEdgesWithTheirDirection() {
        ResidualEdge forwardEdge = index.find(forward(3)).orElseThrow();
        ResidualEdge backwardEdge = index.find(backward(3)).orElseThrow();

        assertAll(
                () -> assertEquals(TWO, forwardEdge.from()),
                () -> assertEquals(THREE, forwardEdge.to()),
                () -> assertEquals(THREE, backwardEdge.from()),
                () -> assertEquals(TWO, backwardEdge.to()));
    }

    @Test
    void indexReturnsEmptyForAnEdgeOutsideTheProblem() {
        assertEquals(Optional.empty(), index.find(forward(99)));
    }

    @Test
    void namesAForwardEdgeInItsOwnDirectionAndABackwardEdgeTheOtherWay() {
        assertEquals("Edge 2->3", names.describe(forward(3)));
        assertEquals("Edge 3->2", names.describe(backward(3)));
    }

    @Test
    void labelsTheSourceSAndTheSinkT() {
        assertAll(
                () -> assertEquals("Edge S->2", names.describe(forward(1))),
                () -> assertEquals("Edge 2->S", names.describe(backward(1))),
                () -> assertEquals("Edge 2->T", names.describe(forward(4))),
                () -> assertEquals("Edge T->2", names.describe(backward(4))));
    }

    @Test
    void namesANodeWithItsLabel() {
        assertEquals("S", names.node(S));
        assertEquals("T", names.node(T));
        assertEquals("3", names.node(THREE));
    }

    @Test
    void rejectsAnEdgeOutsideTheProblemBecauseCallersCheckMembershipFirst() {
        assertThrows(IllegalArgumentException.class, () -> names.describe(forward(99)));
    }

    @Test
    void rejectsMissingDependencies() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> new ResidualEdgeIndex(null)),
                () -> assertThrows(IllegalArgumentException.class, () -> new ResidualEdgeNames(null, index)),
                () -> assertThrows(IllegalArgumentException.class, () -> new ResidualEdgeNames(network(), null)));
    }
}
