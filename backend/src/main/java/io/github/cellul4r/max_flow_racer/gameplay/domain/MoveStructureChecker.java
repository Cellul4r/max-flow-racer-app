package io.github.cellul4r.max_flow_racer.gameplay.domain;

import java.util.List;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

/**
 * Checks that a move is well-formed, in both Guided and Challenge Mode. It
 * never judges whether the numbers are right: its rules see no snapshot, so
 * Challenge Mode can save wrong values without a hint (FR-075). Guided Mode
 * correctness is a separate checker.
 *
 * <p>It only decides the order of its {@link MoveRule}s and reports the first
 * violation; a new structural check is a new rule added to the list.
 */
public final class MoveStructureChecker {
    private static final List<MoveRule> RULES = List.of(
            new PathNotEmptyRule(),
            new KnownResidualEdgesRule(),
            new SimplePathRule(),
            new BottleneckRangeRule(),
            new EditRangeRule(),
            new UniqueEditsRule());

    /** Throws {@link InvalidMoveException} with a player-safe message for the first problem found. */
    public void check(FlowNetwork network, AugmentationMove move) {
        if (network == null || move == null) {
            throw new IllegalArgumentException("Network and move must not be null");
        }
        ResidualEdgeIndex edges = new ResidualEdgeIndex(network);
        MoveContext context = new MoveContext(network, edges, new ResidualEdgeNames(network, edges), move);
        for (MoveRule rule : RULES) {
            Optional<String> violation = rule.violation(context);
            if (violation.isPresent()) {
                throw new InvalidMoveException(violation.get());
            }
        }
    }
}
