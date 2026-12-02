package io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided.GuidedMoveValidation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided.IncorrectMoveException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.MoveLimits;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.Edge;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;

/**
 * Marks a final answer in the same way in both modes (FR-061, FR-068), part by
 * part, and stops at the first part that fails:
 * <ol>
 * <li><b>Moves:</b> the active moves are replayed from the original residual
 * graph, and each must pass the Guided rules: a positive-capacity path, the
 * exact bottleneck, and exactly correct edits.</li>
 * <li><b>Flow:</b> the value equals the sum of the bottlenecks, and no path
 * with capacity left goes from the source to the sink. Because every replayed
 * snapshot is exact, that is precisely when the flow is maximum
 * (max-flow/min-cut theorem), so no stored reference value is needed.</li>
 * <li><b>Cut:</b> the source side contains the source but not the sink, the
 * cut edges are exactly the original edges going out of it (edges coming back
 * in do not count), and their capacities add up to the flow. Any minimum cut
 * is accepted.</li>
 * </ol>
 * A malformed answer is rejected before marking with
 * {@link InvalidFinalAnswerException}.
 *
 * <p>
 * Moves reach the checker only after they passed the structure check on
 * submission, and structure does not depend on the snapshot, so only
 * {@link IncorrectMoveException} can occur during the replay.
 */
public final class FinalAnswerChecker {
    private static final String MAX_FLOW_TEXT = String.format(Locale.ROOT, "%,d", MoveLimits.MAX_ENTERED_VALUE);

    private final GuidedMoveValidation exactMoves;

    public FinalAnswerChecker(GuidedMoveValidation exactMoves) {
        if (exactMoves == null) {
            throw new IllegalArgumentException("Move validation must not be null");
        }
        this.exactMoves = exactMoves;
    }

    /**
     * Empty when the whole answer is correct; otherwise the first part that failed.
     */
    public Optional<FinalAnswerFailure> check(FlowNetwork network, List<AugmentationMove> activeMoves,
            FinalAnswer answer) {
        if (network == null || activeMoves == null || answer == null) {
            throw new IllegalArgumentException("Network, moves, and answer must not be null");
        }
        requireWellFormed(network, answer);

        PlayerSnapshot snapshot = PlayerSnapshot.initial(network);
        long bottlenecks = 0;
        // replay the move from the start of flow network and augmentation moves
        for (AugmentationMove move : activeMoves) {
            try {
                // reuse the guided move validation to check the moves.
                exactMoves.validate(network, snapshot, move);
            } catch (IncorrectMoveException incorrect) {
                return Optional.of(FinalAnswerFailure.MOVES);
            }
            snapshot = snapshot.withEdits(move.edits());
            bottlenecks += move.bottleneck();
        }

        boolean pathLeft = new ResidualReachability(network).fromSource(snapshot).contains(network.sink());
        if (answer.flow() != bottlenecks || pathLeft) {
            return Optional.of(FinalAnswerFailure.FLOW);
        }
        if (!isMinimumCut(network, answer)) {
            return Optional.of(FinalAnswerFailure.CUT);
        }
        return Optional.empty();
    }

    private static void requireWellFormed(FlowNetwork network, FinalAnswer answer) {
        if (answer.flow() < 0 || answer.flow() > MoveLimits.MAX_ENTERED_VALUE) {
            throw new InvalidFinalAnswerException("The flow must be between 0 and " + MAX_FLOW_TEXT + ".");
        }
        for (NodeId node : answer.sourceSide()) {
            if (!network.nodes().contains(node)) {
                throw new InvalidFinalAnswerException("Node " + node.value() + " is not in this problem.");
            }
        }
        Set<EdgeId> edgeIds = new HashSet<>();
        network.edges().forEach(edge -> edgeIds.add(edge.id()));
        for (EdgeId edge : answer.cutEdges()) {
            if (!edgeIds.contains(edge)) {
                throw new InvalidFinalAnswerException("Edge " + edge.value() + " is not in this problem.");
            }
        }
    }

    /**
     * Called only once the flow is known to be maximum, so "adds up to the flow"
     * means minimum.
     */
    private static boolean isMinimumCut(FlowNetwork network, FinalAnswer answer) {
        Set<NodeId> side = answer.sourceSide();
        if (!side.contains(network.source()) || side.contains(network.sink())) {
            return false;
        }
        Set<EdgeId> leaving = new HashSet<>();
        long capacity = 0;
        for (Edge edge : network.edges()) {
            if (side.contains(edge.from()) && !side.contains(edge.to())) {
                leaving.add(edge.id());
                capacity += edge.capacity();
            }
        }
        return answer.cutEdges().equals(leaving) && capacity == answer.flow();
    }
}
