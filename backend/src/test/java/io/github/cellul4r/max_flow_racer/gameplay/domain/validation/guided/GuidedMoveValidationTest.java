package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdit;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.InvalidMoveException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.MoveStructureChecker;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

/**
 * Guided Mode: structure first, then mathematical correctness. Messages name
 * what is wrong and which residual edge, never the correct value. Network:
 * S=1, 2, 3, T=4 from {@code GameplayFixtures}; forward capacities
 * S->2 3, S->3 2, 2->3 1, 2->T 2, 3->T 3.
 */
class GuidedMoveValidationTest {
    private final FlowNetwork network = network();
    private final PlayerSnapshot start = PlayerSnapshot.initial(network);
    private final GuidedMoveValidation validation = new GuidedMoveValidation(new MoveStructureChecker());

    /** S->2->T, bottleneck 2, with exactly the right edits. */
    private static final List<ResidualEdgeId> S_2_T = List.of(forward(1), forward(4));
    private static final List<ResidualEdit> RIGHT_EDITS = List.of(
            new ResidualEdit(forward(1), 1), new ResidualEdit(backward(1), 2),
            new ResidualEdit(forward(4), 0), new ResidualEdit(backward(4), 2));

    // ---- accepted ----

    @Test
    void acceptsAMoveWithTheExactBottleneckAndExactEdits() {
        assertDoesNotThrow(() -> validation.validate(network, start, new AugmentationMove(S_2_T, 2, RIGHT_EDITS)));
    }

    @Test
    void acceptsACorrectMoveThroughABackwardEdge() {
        AugmentationMove first = new AugmentationMove(List.of(forward(1), forward(3), forward(5)), 1, List.of(
                new ResidualEdit(forward(1), 2), new ResidualEdit(backward(1), 1),
                new ResidualEdit(forward(3), 0), new ResidualEdit(backward(3), 1),
                new ResidualEdit(forward(5), 2), new ResidualEdit(backward(5), 1)));
        validation.validate(network, start, first);
        PlayerSnapshot afterFirst = start.withEdits(first.edits());

        AugmentationMove throughBackwardEdge = new AugmentationMove(List.of(forward(2), backward(3), forward(4)), 1,
                List.of(
                        new ResidualEdit(forward(2), 1), new ResidualEdit(backward(2), 1),
                        new ResidualEdit(backward(3), 0), new ResidualEdit(forward(3), 1),
                        new ResidualEdit(forward(4), 1), new ResidualEdit(backward(4), 1)));

        assertDoesNotThrow(() -> validation.validate(network, afterFirst, throughBackwardEdge));
    }

    @Test
    void anEditThatKeepsAnOffPathValueIsNotAChange() {
        List<ResidualEdit> edits = new java.util.ArrayList<>(RIGHT_EDITS);
        edits.add(new ResidualEdit(forward(5), 3));

        assertDoesNotThrow(() -> validation.validate(network, start, new AugmentationMove(S_2_T, 2, edits)));
    }

    // ---- path ----

    @Test
    void rejectsAPathThroughAResidualEdgeWithNoCapacityLeft() {
        assertIncorrect(new AugmentationMove(List.of(forward(2), backward(3), forward(4)), 1, List.of()),
                MoveStage.PATH, backward(3), "Edge 3->2 has no capacity left, so it cannot be on the path.");
    }

    // ---- bottleneck ----

    @Test
    void rejectsABottleneckLargerThanAnEdgeOnThePathCanCarryAndNamesThatEdge() {
        assertIncorrect(new AugmentationMove(S_2_T, 3, RIGHT_EDITS),
                MoveStage.BOTTLENECK, forward(4), "Bottleneck 3 is more than Edge 2->T can carry.");
    }

    @Test
    void rejectsABottleneckSmallerThanTheSmallestCapacityWithoutNamingAnEdge() {
        assertIncorrect(new AugmentationMove(S_2_T, 1, RIGHT_EDITS),
                new IncorrectMove(MoveStage.BOTTLENECK, Optional.empty(),
                        "Bottleneck 1 is less than the smallest capacity on the path."));
    }

    // ---- residual edits ----

    @Test
    void rejectsAPathEdgeThatWasNotEdited() {
        assertIncorrect(new AugmentationMove(S_2_T, 2, List.of(
                        new ResidualEdit(backward(1), 2), new ResidualEdit(forward(4), 0),
                        new ResidualEdit(backward(4), 2))),
                MoveStage.RESIDUALS, forward(1),
                "Edge S->2 is on the path: subtract the bottleneck (2) from its capacity.");
    }

    @Test
    void rejectsAPathEdgeReducedByTheWrongAmount() {
        assertIncorrect(new AugmentationMove(S_2_T, 2, replace(RIGHT_EDITS, new ResidualEdit(forward(4), 1))),
                MoveStage.RESIDUALS, forward(4),
                "Edge 2->T is on the path: subtract the bottleneck (2) from its capacity.");
    }

    @Test
    void rejectsABackwardEdgeOfAPathEdgeThatDidNotGetTheBottleneckAdded() {
        assertIncorrect(new AugmentationMove(S_2_T, 2, replace(RIGHT_EDITS, new ResidualEdit(backward(1), 1))),
                MoveStage.RESIDUALS, backward(1),
                "Edge 2->S is the backward edge of a path edge: add the bottleneck (2) to its capacity.");
    }

    @Test
    void namesTheOppositeAsAForwardEdgeWhenThePathUsesABackwardEdge() {
        PlayerSnapshot afterFirst = start.withEdits(List.of(
                new ResidualEdit(forward(1), 2), new ResidualEdit(backward(1), 1),
                new ResidualEdit(forward(3), 0), new ResidualEdit(backward(3), 1),
                new ResidualEdit(forward(5), 2), new ResidualEdit(backward(5), 1)));
        AugmentationMove move = new AugmentationMove(List.of(forward(2), backward(3), forward(4)), 1, List.of(
                new ResidualEdit(forward(2), 1), new ResidualEdit(backward(2), 1),
                new ResidualEdit(backward(3), 0),
                new ResidualEdit(forward(4), 1), new ResidualEdit(backward(4), 1)));

        var failure = assertThrows(IncorrectMoveException.class, () -> validation.validate(network, afterFirst, move));
        assertEquals(IncorrectMove.at(MoveStage.RESIDUALS, forward(3),
                        "Edge 2->3 is the forward edge of a path edge: add the bottleneck (1) to its capacity."),
                failure.incorrectMove());
    }

    @Test
    void rejectsAChangeToAnEdgeOffThePath() {
        List<ResidualEdit> edits = new java.util.ArrayList<>(RIGHT_EDITS);
        edits.add(new ResidualEdit(forward(5), 1));

        assertIncorrect(new AugmentationMove(S_2_T, 2, edits),
                MoveStage.RESIDUALS, forward(5), "Edge 3->T is not on the path: keep its capacity unchanged.");
    }

    // ---- order and boundaries ----

    @Test
    void reportsOnlyTheFirstProblemPathThenBottleneckThenResiduals() {
        assertEquals(MoveStage.PATH, incorrect(
                new AugmentationMove(List.of(forward(2), backward(3), forward(4)), 9, List.of())).stage());
        assertEquals(MoveStage.BOTTLENECK, incorrect(new AugmentationMove(S_2_T, 3, List.of())).stage());
    }

    @Test
    void checksStructureFirstSoAMalformedMoveIsInvalidNotIncorrect() {
        assertThrows(InvalidMoveException.class,
                () -> validation.validate(network, start, new AugmentationMove(List.of(), 1, List.of())));
        assertThrows(InvalidMoveException.class,
                () -> validation.validate(network, start, new AugmentationMove(List.of(forward(1), forward(3)), 1,
                        List.of())));
    }

    @Test
    void rejectsMissingArguments() {
        AugmentationMove move = new AugmentationMove(S_2_T, 2, RIGHT_EDITS);
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> validation.validate(null, start, move)),
                () -> assertThrows(IllegalArgumentException.class, () -> validation.validate(network, null, move)),
                () -> assertThrows(IllegalArgumentException.class, () -> validation.validate(network, start, null)),
                () -> assertThrows(IllegalArgumentException.class, () -> new GuidedMoveValidation(null)));
    }

    private void assertIncorrect(AugmentationMove move, MoveStage stage, ResidualEdgeId edge, String message) {
        assertIncorrect(move, new IncorrectMove(stage, Optional.of(edge), message));
    }

    private void assertIncorrect(AugmentationMove move, IncorrectMove expected) {
        assertEquals(expected, incorrect(move));
    }

    private IncorrectMove incorrect(AugmentationMove move) {
        var failure = assertThrows(IncorrectMoveException.class, () -> validation.validate(network, start, move));
        assertEquals(failure.incorrectMove().message(), failure.getMessage());
        return failure.incorrectMove();
    }

    private static List<ResidualEdit> replace(List<ResidualEdit> edits, ResidualEdit replacement) {
        return edits.stream()
                .map(edit -> edit.residualEdge().equals(replacement.residualEdge()) ? replacement : edit)
                .toList();
    }
}
