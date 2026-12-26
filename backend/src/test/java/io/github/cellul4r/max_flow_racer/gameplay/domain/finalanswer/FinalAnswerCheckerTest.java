package io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdit;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided.GuidedMoveValidation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.MoveStructureChecker;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.ReferenceFlowAnalyzer;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;

/**
 * The final answer is marked in three parts, in order, and only the first
 * failing part is named: moves, then flow, then cut (GAMEPLAY-CORE US3).
 * Network: S=1, 2, 3, T=4 from {@code GameplayFixtures}; maximum flow 5.
 */
class FinalAnswerCheckerTest {
    private final FinalAnswerChecker checker = new FinalAnswerChecker(
            new GuidedMoveValidation(new MoveStructureChecker()));

    // ---- correct answers ----

    @Test
    void theExactMovesTheMaximumFlowAndAnyMinimumCutPass() {
        assertEquals(Optional.empty(), check(solution(), answer(5, Set.of(S), 1, 2)));
        assertEquals(Optional.empty(), check(solution(), answer(5, Set.of(S, TWO), 2, 3, 4)));
        assertEquals(Optional.empty(), check(solution(), answer(5, Set.of(S, TWO, THREE), 4, 5)));
    }

    @Test
    void theVerifiedFlowMatchesTheReferenceMaximumFlow() {
        long reference = new ReferenceFlowAnalyzer().analyze(network()).maxFlow();
        int bottlenecks = solution().stream().mapToInt(AugmentationMove::bottleneck).sum();

        assertEquals(reference, bottlenecks);
        assertEquals(Optional.empty(), check(solution(), answer((int) reference, Set.of(S), 1, 2)));
    }

    // ---- part 1: moves ----

    @Test
    void aWrongBottleneckInAnEarlierMoveFailsTheMoves() {
        // Challenge Mode stored S->2->T with bottleneck 1 although 2 was possible.
        AugmentationMove tooSmall = new AugmentationMove(List.of(forward(1), forward(4)), 1, List.of(
                new ResidualEdit(forward(1), 2), new ResidualEdit(backward(1), 1),
                new ResidualEdit(forward(4), 1), new ResidualEdit(backward(4), 1)));

        assertEquals(Optional.of(FinalAnswerFailure.MOVES),
                check(replaced(0, tooSmall), answer(5, Set.of(S), 1, 2)));
    }

    @Test
    void aWrongEditInAnEarlierMoveFailsTheMovesEvenWhenTheRestLooksRight() {
        AugmentationMove wrongEdit = new AugmentationMove(List.of(forward(2), forward(5)), 2, List.of(
                new ResidualEdit(forward(2), 0), new ResidualEdit(backward(2), 2),
                new ResidualEdit(forward(5), 2), new ResidualEdit(backward(5), 2)));

        assertEquals(Optional.of(FinalAnswerFailure.MOVES),
                check(replaced(1, wrongEdit), answer(5, Set.of(S), 1, 2)));
    }

    @Test
    void movesAreReportedFirstWhenFlowAndCutAreAlsoWrong() {
        AugmentationMove wrongEdit = new AugmentationMove(List.of(forward(1), forward(4)), 2, List.of(
                new ResidualEdit(forward(1), 3)));

        assertEquals(Optional.of(FinalAnswerFailure.MOVES),
                check(replaced(0, wrongEdit), answer(1, Set.of(S, THREE), 2)));
    }

    // ---- part 2: flow ----

    @Test
    void aFlowThatIsNotTheSumOfTheBottlenecksFails() {
        assertEquals(Optional.of(FinalAnswerFailure.FLOW), check(solution(), answer(4, Set.of(S), 1, 2)));
        assertEquals(Optional.of(FinalAnswerFailure.FLOW), check(solution(), answer(6, Set.of(S), 1, 2)));
    }

    @Test
    void stoppingWhileAPathIsLeftFailsTheFlowEvenWhenEveryMoveIsRight() {
        // Two exact moves give 4, but S->2->3->T still has capacity 1.
        List<AugmentationMove> twoMoves = solution().subList(0, 2);

        assertEquals(Optional.of(FinalAnswerFailure.FLOW), check(twoMoves, answer(4, Set.of(S, TWO), 2, 3, 4)));
        assertEquals(Optional.of(FinalAnswerFailure.FLOW), check(List.of(), answer(0, Set.of(S), 1, 2)));
    }

    @Test
    void flowIsReportedBeforeAWrongCut() {
        assertEquals(Optional.of(FinalAnswerFailure.FLOW), check(solution(), answer(4, Set.of(T))));
    }

    // ---- part 3: cut (each wrong cut below still adds up to 5, so capacity alone cannot catch it) ----

    @Test
    void aSourceSideWithoutTheSourceFails() {
        // 2->T and 3->T are exactly the edges leaving {2, 3} and add up to 5, but S is not in it.
        assertEquals(Optional.of(FinalAnswerFailure.CUT), check(solution(), answer(5, Set.of(TWO, THREE), 4, 5)));
    }

    @Test
    void aSourceSideWithTheSinkFails() {
        assertEquals(Optional.of(FinalAnswerFailure.CUT),
                check(solution(), answer(5, Set.of(S, TWO, THREE, T), 1, 2)));
    }

    @Test
    void cutEdgesThatDoNotLeaveTheSourceSideFail() {
        // S->2 and S->3 are the cut of {S}; for {S, 2}, S->2 is inside and 2->3, 2->T are missing.
        assertEquals(Optional.of(FinalAnswerFailure.CUT), check(solution(), answer(5, Set.of(S, TWO), 1, 2)));
    }

    @Test
    void anEdgeThatTouchesNeitherSideCorrectlyIsNotACutEdge() {
        // For {S, 2}: S->3 and 2->T leave it, but 3->T does not, and 2->3 is missing.
        assertEquals(Optional.of(FinalAnswerFailure.CUT), check(solution(), answer(5, Set.of(S, TWO), 2, 5)));
    }

    @Test
    void aCutThatIsNotMinimumFails() {
        // {S, 3}: its leaving edges S->2 (3) + 3->T (3) = 6, more than the maximum flow 5.
        assertEquals(Optional.of(FinalAnswerFailure.CUT), check(solution(), answer(5, Set.of(S, THREE), 1, 5)));
    }

    @Test
    void eachFailureHasAMessageThatNamesOnlyThePart() {
        assertEquals("One of your moves is incorrect.", FinalAnswerFailure.MOVES.message());
        assertEquals("The flow is not maximum.", FinalAnswerFailure.FLOW.message());
        assertEquals("The cut is not a minimum cut.", FinalAnswerFailure.CUT.message());
    }

    // ---- malformed answers are rejected, not marked ----

    @Test
    void aFlowOutsideTheAllowedRangeIsMalformed() {
        assertMalformed(answer(-1, Set.of(S), 1, 2), "The flow must be between 0 and 9,999.");
        assertMalformed(answer(10_000, Set.of(S), 1, 2), "The flow must be between 0 and 9,999.");
    }

    @Test
    void aNodeOrEdgeOutsideTheProblemIsMalformed() {
        assertMalformed(answer(5, Set.of(S, new NodeId(9)), 1, 2), "Node 9 is not in this problem.");
        assertMalformed(answer(5, Set.of(S), 1, 2, 9), "Edge 9 is not in this problem.");
    }

    @Test
    void aMalformedAnswerIsRejectedBeforeTheMovesAreMarked() {
        AugmentationMove wrongEdit = new AugmentationMove(List.of(forward(1), forward(4)), 2, List.of(
                new ResidualEdit(forward(1), 3)));

        assertThrows(InvalidFinalAnswerException.class,
                () -> check(replaced(0, wrongEdit), answer(5, Set.of(new NodeId(9)))));
    }

    @Test
    void rejectsMissingInput() {
        FinalAnswer answer = answer(5, Set.of(S), 1, 2);
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> new FinalAnswerChecker(null)),
                () -> assertThrows(IllegalArgumentException.class, () -> checker.check(null, solution(), answer)),
                () -> assertThrows(IllegalArgumentException.class, () -> checker.check(network(), null, answer)),
                () -> assertThrows(IllegalArgumentException.class, () -> checker.check(network(), solution(), null)));
    }

    // ---- helpers ----

    private Optional<FinalAnswerFailure> check(List<AugmentationMove> moves, FinalAnswer answer) {
        return checker.check(network(), moves, answer);
    }

    private void assertMalformed(FinalAnswer answer, String message) {
        var failure = assertThrows(InvalidFinalAnswerException.class, () -> check(solution(), answer));
        assertEquals(message, failure.getMessage());
    }

    private static FinalAnswer answer(int flow, Set<NodeId> sourceSide, long... cutEdges) {
        Set<EdgeId> edges = Arrays.stream(cutEdges).mapToObj(EdgeId::new).collect(Collectors.toSet());
        return new FinalAnswer(flow, sourceSide, edges);
    }

    private static List<AugmentationMove> replaced(int index, AugmentationMove move) {
        List<AugmentationMove> moves = new ArrayList<>(solution());
        moves.set(index, move);
        return moves;
    }
}
