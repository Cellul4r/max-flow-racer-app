package io.github.cellul4r.max_flow_racer.gameplay.domain;

import java.util.List;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdit;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.Edge;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualDirection;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

/**
 * A small network for gameplay tests: source S = 1, sink T = 4, inner nodes 2
 * and 3. Edge 3 (2 -> 3) lets a path use its backward edge 3 -> 2.
 *
 * <pre>
 * edge 1: S -> 2 capacity 3      edge 4: 2 -> T capacity 2
 * edge 2: S -> 3 capacity 2      edge 5: 3 -> T capacity 3
 * edge 3: 2 -> 3 capacity 1
 * </pre>
 */
public final class GameplayFixtures {
    public static final NodeId S = new NodeId(1);
    public static final NodeId TWO = new NodeId(2);
    public static final NodeId THREE = new NodeId(3);
    public static final NodeId T = new NodeId(4);

    private GameplayFixtures() {
    }

    public static FlowNetwork network() {
        return new FlowNetwork(
                List.of(S, TWO, THREE, T),
                List.of(
                        new Edge(new EdgeId(1), S, TWO, 3),
                        new Edge(new EdgeId(2), S, THREE, 2),
                        new Edge(new EdgeId(3), TWO, THREE, 1),
                        new Edge(new EdgeId(4), TWO, T, 2),
                        new Edge(new EdgeId(5), THREE, T, 3)),
                S,
                T);
    }

    /**
     * The three exactly right moves that reach the maximum flow 5:
     * S->2->T (2), S->3->T (2), then S->2->3->T (1). Afterwards no residual
     * edge leaves S, and {S}, {S, 2}, and {S, 2, 3} are all minimum cuts.
     */
    public static List<AugmentationMove> solution() {
        return List.of(
                new AugmentationMove(List.of(forward(1), forward(4)), 2, List.of(
                        new ResidualEdit(forward(1), 1), new ResidualEdit(backward(1), 2),
                        new ResidualEdit(forward(4), 0), new ResidualEdit(backward(4), 2))),
                new AugmentationMove(List.of(forward(2), forward(5)), 2, List.of(
                        new ResidualEdit(forward(2), 0), new ResidualEdit(backward(2), 2),
                        new ResidualEdit(forward(5), 1), new ResidualEdit(backward(5), 2))),
                new AugmentationMove(List.of(forward(1), forward(3), forward(5)), 1, List.of(
                        new ResidualEdit(forward(1), 0), new ResidualEdit(backward(1), 3),
                        new ResidualEdit(forward(3), 0), new ResidualEdit(backward(3), 1),
                        new ResidualEdit(forward(5), 0), new ResidualEdit(backward(5), 3))));
    }

    public static ResidualEdgeId forward(long edgeId) {
        return new ResidualEdgeId(new EdgeId(edgeId), ResidualDirection.FORWARD);
    }

    public static ResidualEdgeId backward(long edgeId) {
        return new ResidualEdgeId(new EdgeId(edgeId), ResidualDirection.BACKWARD);
    }
}
