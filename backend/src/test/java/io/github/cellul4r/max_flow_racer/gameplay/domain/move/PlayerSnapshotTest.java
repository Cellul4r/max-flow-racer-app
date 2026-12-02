package io.github.cellul4r.max_flow_racer.gameplay.domain.move;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

class PlayerSnapshotTest {
    private final PlayerSnapshot initial = PlayerSnapshot.initial(network());

    @Test
    void startsWithForwardEdgesAtTheirCapacityAndBackwardEdgesAtZeroInFactoryOrder() {
        assertEquals(List.of(
                forward(1), backward(1), forward(2), backward(2), forward(3), backward(3),
                forward(4), backward(4), forward(5), backward(5)),
                new ArrayList<>(initial.capacities().keySet()));
        assertAll(
                () -> assertEquals(3, initial.capacityOf(forward(1))),
                () -> assertEquals(0, initial.capacityOf(backward(1))),
                () -> assertEquals(1, initial.capacityOf(forward(3))),
                () -> assertEquals(0, initial.capacityOf(backward(3))),
                () -> assertEquals(3, initial.capacityOf(forward(5))));
    }

    @Test
    void replacesOnlyTheEditedEdgesExactlyAsTypedEvenWhenTheValueIsWrong() {
        PlayerSnapshot next = initial.withEdits(List.of(
                new ResidualEdit(forward(1), 1),
                new ResidualEdit(backward(1), 99)));

        assertAll(
                () -> assertEquals(1, next.capacityOf(forward(1))),
                () -> assertEquals(99, next.capacityOf(backward(1))),
                () -> assertEquals(2, next.capacityOf(forward(2))),
                () -> assertEquals(0, next.capacityOf(backward(3))),
                () -> assertEquals(initial.capacities().keySet(), next.capacities().keySet()));
    }

    @Test
    void returnsANewSnapshotAndLeavesTheOriginalUnchanged() {
        PlayerSnapshot next = initial.withEdits(List.of(new ResidualEdit(forward(1), 0)));

        assertNotSame(initial, next);
        assertEquals(3, initial.capacityOf(forward(1)));
        assertEquals(0, next.capacityOf(forward(1)));
    }

    @Test
    void noEditsGiveAnEqualSnapshot() {
        assertEquals(initial, initial.withEdits(List.of()));
    }

    @Test
    void comparesByValueSoUndoCanCheckTheExactSnapshot() {
        PlayerSnapshot first = initial.withEdits(List.of(new ResidualEdit(backward(3), 7)));
        PlayerSnapshot second = PlayerSnapshot.initial(network()).withEdits(List.of(new ResidualEdit(backward(3), 7)));

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
        assertNotEquals(initial, first);
    }

    @Test
    void capacitiesCannotBeModifiedFromOutside() {
        assertThrows(UnsupportedOperationException.class, () -> initial.capacities().put(forward(1), 0));
    }

    @Test
    void rejectsAnEdgeOutsideTheProblemOrANegativeValueBecauseTheCheckerRunsFirst() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class,
                        () -> initial.withEdits(List.of(new ResidualEdit(forward(99), 1)))),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> initial.withEdits(List.of(new ResidualEdit(forward(1), -1)))),
                () -> assertThrows(IllegalArgumentException.class, () -> initial.capacityOf(forward(99))));
    }

    @Test
    void rejectsMissingInput() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> PlayerSnapshot.initial(null)),
                () -> assertThrows(IllegalArgumentException.class, () -> initial.withEdits(null)),
                () -> assertThrows(IllegalArgumentException.class, () -> initial.capacityOf((ResidualEdgeId) null)));
    }
}
