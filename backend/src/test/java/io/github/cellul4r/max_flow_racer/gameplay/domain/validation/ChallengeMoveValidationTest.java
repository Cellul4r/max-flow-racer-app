package io.github.cellul4r.max_flow_racer.gameplay.domain.validation;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdit;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.InvalidMoveException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.MoveStructureChecker;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

/**
 * Challenge Mode checks only the structure: mathematically wrong moves are
 * accepted without any hint, so they can be saved as drafts (FR-075).
 */
class ChallengeMoveValidationTest {
    private final FlowNetwork network = network();
    private final PlayerSnapshot start = PlayerSnapshot.initial(network);
    private final ChallengeMoveValidation validation = new ChallengeMoveValidation(new MoveStructureChecker());

    /** Each of these is wrong in Guided Mode. */
    static List<AugmentationMove> wrongButWellFormedMoves() {
        return List.of(
                // a backward edge with no capacity on the path
                new AugmentationMove(List.of(forward(2), backward(3), forward(4)), 1, List.of()),
                // bottleneck too large, and too small
                new AugmentationMove(List.of(forward(1), forward(4)), 3, List.of()),
                new AugmentationMove(List.of(forward(1), forward(4)), 1, List.of()),
                // wrong edits, including a deliberately wrong value and a change off the path
                new AugmentationMove(List.of(forward(1), forward(4)), 2, List.of(
                        new ResidualEdit(forward(1), 99), new ResidualEdit(forward(5), 0))));
    }

    @ParameterizedTest
    @MethodSource("wrongButWellFormedMoves")
    void acceptsMathematicallyWrongMovesWithoutAnyHint(AugmentationMove move) {
        assertDoesNotThrow(() -> validation.validate(network, start, move));
    }

    @Test
    void stillRejectsMalformedMoves() {
        var failure = assertThrows(InvalidMoveException.class,
                () -> validation.validate(network, start, new AugmentationMove(List.of(forward(1), forward(3)), 1,
                        List.of())));
        assertEquals("The path must end at T.", failure.getMessage());
    }

    @Test
    void rejectsMissingArguments() {
        AugmentationMove move = new AugmentationMove(List.of(forward(1), forward(4)), 2, List.of());
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> validation.validate(null, start, move)),
                () -> assertThrows(IllegalArgumentException.class, () -> validation.validate(network, null, move)),
                () -> assertThrows(IllegalArgumentException.class, () -> validation.validate(network, start, null)),
                () -> assertThrows(IllegalArgumentException.class, () -> new ChallengeMoveValidation(null)));
    }
}
