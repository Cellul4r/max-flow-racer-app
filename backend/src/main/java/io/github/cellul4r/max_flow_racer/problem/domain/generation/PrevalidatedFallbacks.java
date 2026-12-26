package io.github.cellul4r.max_flow_racer.problem.domain.generation;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.Edge;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Frozen dag-v1 snapshots, materialized from the first successful requested seeds 0, 1, 2. */
final class PrevalidatedFallbacks implements FallbackCatalog {
    private static final Map<Difficulty, List<FallbackEntry>> CATALOG = Map.of(
            Difficulty.EASY, List.of(
                    fixture(1, 0, -4962768465676381896L, 5, new int[][]{
                            {1,2,9}, {2,3,3}, {3,4,4}, {4,5,9}, {2,4,7}, {3,5,7}}),
                    fixture(2, 1, -4964420948893066024L, 5, new int[][]{
                            {1,2,7}, {2,3,8}, {3,4,5}, {4,5,8}, {2,4,5}, {1,4,2}}),
                    fixture(3, 2, -1817970389778669801L, 5, new int[][]{
                            {1,2,6}, {2,3,6}, {3,4,8}, {4,5,1}, {2,5,2}, {1,3,5}})),
            Difficulty.MEDIUM, List.of(
                    fixture(1, 0, 4437113781045784766L, 7, new int[][]{
                            {1,2,4}, {2,3,12}, {3,4,10}, {4,5,2}, {5,6,3}, {6,7,5},
                            {1,5,1}, {1,6,4}, {2,7,7}, {2,5,15}}),
                    fixture(2, 1, -4964420948893066024L, 7, new int[][]{
                            {1,2,7}, {2,3,13}, {3,4,5}, {4,5,7}, {5,6,15}, {6,7,13},
                            {1,5,11}, {5,7,12}, {1,3,4}, {4,7,1}}),
                    fixture(3, 2, -4959463499243013640L, 7, new int[][]{
                            {1,2,11}, {2,3,13}, {3,4,6}, {4,5,10}, {5,6,3}, {6,7,6},
                            {5,7,10}, {4,6,12}, {3,6,9}, {1,5,7}})),
            Difficulty.HARD, List.of(
                    fixture(1, 0, -8292973307042192125L, 9, new int[][]{
                            {1,2,6}, {2,3,6}, {3,4,2}, {4,5,11}, {5,6,14}, {6,7,17}, {7,8,9}, {8,9,17},
                            {1,3,6}, {2,9,6}, {3,9,6}, {2,7,4}, {1,7,4}, {4,8,1}, {1,5,20}}),
                    fixture(2, 1, 6410576364588137014L, 9, new int[][]{
                            {1,2,13}, {2,3,13}, {3,4,12}, {4,5,18}, {5,6,12}, {6,7,2}, {7,8,12}, {8,9,11},
                            {1,3,13}, {2,9,13}, {3,9,13}, {2,6,18}, {1,4,11}, {3,8,14}, {4,9,3}}),
                    fixture(3, 2, 9164759175887871693L, 9, new int[][]{
                            {1,2,5}, {2,3,5}, {3,4,1}, {4,5,8}, {5,6,3}, {6,7,16}, {7,8,6}, {8,9,17},
                            {1,3,5}, {2,9,5}, {3,9,5}, {1,4,3}, {5,7,10}, {1,5,16}, {6,9,10}})));

    @Override
    public FallbackEntry select(Difficulty difficulty, long requestedSeed) {
        if (difficulty == null) {
            throw new IllegalArgumentException("Difficulty must not be null");
        }
        return CATALOG.get(difficulty).get((int) Math.floorMod(requestedSeed, 3L));
    }

    private static FallbackEntry fixture(int ordinal, long requestedSeed, long candidateSeed,
            int count, int[][] connections) {
        List<NodeId> nodes = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            nodes.add(new NodeId(i));
        }
        List<Edge> edges = new ArrayList<>();
        for (int[] connection : connections) {
            edges.add(new Edge(new EdgeId(edges.size() + 1L),
                    nodes.get(connection[0] - 1), nodes.get(connection[1] - 1), connection[2]));
        }
        return new FallbackEntry(new FallbackProvenance(ordinal, requestedSeed, candidateSeed),
                new FlowNetwork(nodes, edges, nodes.getFirst(), nodes.getLast()));
    }
}
