package io.github.cellul4r.max_flow_racer.gameplay.domain.move;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

class AugmentationMoveTest {

    @Test
    void keepsThePathBottleneckAndEditsAsTyped() {
        AugmentationMove move = new AugmentationMove(List.of(forward(1), forward(4)), 2,
                List.of(new ResidualEdit(forward(1), 1)));

        assertEquals(List.of(forward(1), forward(4)), move.path());
        assertEquals(2, move.bottleneck());
        assertEquals(List.of(new ResidualEdit(forward(1), 1)), move.edits());
    }

    @Test
    void copiesTheListsSoTheMoveCannotChangeAfterItIsChecked() {
        List<ResidualEdgeId> path = new ArrayList<>(List.of(forward(1), forward(4)));
        List<ResidualEdit> edits = new ArrayList<>(List.of(new ResidualEdit(forward(1), 1)));
        AugmentationMove move = new AugmentationMove(path, 2, edits);

        path.add(forward(5));
        edits.clear();

        assertEquals(List.of(forward(1), forward(4)), move.path());
        assertEquals(1, move.edits().size());
        assertThrows(UnsupportedOperationException.class, () -> move.path().add(forward(5)));
    }

    @Test
    void equalMovesAreEqualSoARepeatedRequestCanBeRecognised() {
        AugmentationMove first = new AugmentationMove(List.of(forward(1)), 2, List.of(new ResidualEdit(backward(1), 2)));
        AugmentationMove second = new AugmentationMove(List.of(forward(1)), 2, List.of(new ResidualEdit(backward(1), 2)));

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
        assertNotEquals(first, new AugmentationMove(List.of(forward(1)), 3, List.of()));
    }

    @Test
    void rejectsMissingListsOrEntries() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> new AugmentationMove(null, 1, List.of())),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new AugmentationMove(List.of(forward(1)), 1, null)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new AugmentationMove(Arrays.asList(forward(1), null), 1, List.of())),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new AugmentationMove(List.of(forward(1)), 1, Arrays.asList((ResidualEdit) null))));
    }

    @Test
    void anEditNeedsAResidualEdgeButItsNumberIsCheckedLaterByTheChecker() {
        assertThrows(IllegalArgumentException.class, () -> new ResidualEdit(null, 1));
        assertEquals(-5, new ResidualEdit(forward(1), -5).capacity());
    }
}
