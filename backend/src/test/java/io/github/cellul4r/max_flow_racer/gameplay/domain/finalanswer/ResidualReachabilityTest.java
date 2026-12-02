package io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdit;

/**
 * Which nodes the source can still reach over residual edges with capacity
 * left, in the player's own snapshot. Network: S=1, 2, 3, T=4 from
 * {@code GameplayFixtures}.
 */
class ResidualReachabilityTest {
    private final ResidualReachability reachability = new ResidualReachability(network());
    private final PlayerSnapshot start = PlayerSnapshot.initial(network());

    @Test
    void fromTheOriginalGraphEveryNodeIsReachable() {
        assertEquals(Set.of(S, TWO, THREE, T), reachability.fromSource(start));
    }

    @Test
    void afterTheMaximumFlowOnlyTheSourceIsReachable() {
        PlayerSnapshot finalSnapshot = start;
        for (AugmentationMove move : solution()) {
            finalSnapshot = finalSnapshot.withEdits(move.edits());
        }

        assertEquals(Set.of(S), reachability.fromSource(finalSnapshot));
    }

    @Test
    void aResidualEdgeWithNoCapacityLeftIsNotFollowed() {
        PlayerSnapshot closed = start.withEdits(List.of(
                new ResidualEdit(forward(1), 0), new ResidualEdit(forward(5), 0)));

        assertEquals(Set.of(S, THREE), reachability.fromSource(closed));
    }

    @Test
    void aBackwardEdgeWithCapacityIsFollowed() {
        // S->2 and 3->T are full, so 2 (and from there T) is reachable only over the backward edge 3->2.
        PlayerSnapshot withBackward = start.withEdits(List.of(
                new ResidualEdit(forward(1), 0), new ResidualEdit(forward(5), 0),
                new ResidualEdit(backward(3), 1)));

        assertEquals(Set.of(S, THREE, TWO, T), reachability.fromSource(withBackward));
    }

    @Test
    void rejectsMissingInput() {
        assertThrows(IllegalArgumentException.class, () -> new ResidualReachability(null));
        assertThrows(IllegalArgumentException.class, () -> reachability.fromSource(null));
    }
}
