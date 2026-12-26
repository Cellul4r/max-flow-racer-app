package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;

/** A step as its saved row gives it back: its number, its parent, and the move as typed (no snapshot). */
class SavedStepTest {
    private static final AugmentationMove MOVE = new AugmentationMove(List.of(forward(1), forward(4)), 1, List.of());

    @Test
    void keepsTheNumberParentAndMove() {
        var step = new SavedStep(new StepId(2), Optional.of(new StepId(1)), MOVE);

        assertEquals(new StepId(2), step.id());
        assertEquals(Optional.of(new StepId(1)), step.parent());
        assertEquals(MOVE, step.move());
    }

    @Test
    void rejectsMissingParts() {
        assertThrows(IllegalArgumentException.class, () -> new SavedStep(null, Optional.empty(), MOVE));
        assertThrows(IllegalArgumentException.class, () -> new SavedStep(new StepId(1), null, MOVE));
        assertThrows(IllegalArgumentException.class, () -> new SavedStep(new StepId(1), Optional.empty(), null));
    }
}
