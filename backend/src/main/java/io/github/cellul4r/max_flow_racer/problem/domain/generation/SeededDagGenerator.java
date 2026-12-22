package io.github.cellul4r.max_flow_racer.problem.domain.generation;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.GenerationSettings;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.Edge;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

final class SeededDagGenerator implements CandidateGraphFactory {

    @Override
    public FlowNetwork create(Difficulty difficulty, long seed) {
        if (difficulty == null) {
            throw new IllegalArgumentException("Difficulty must not be null");
        }
        GenerationSettings settings = difficulty.settings();
        int count = settings.nodeCount();
        Random random = new Random(seed);
        List<NodeId> nodes = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            nodes.add(new NodeId(i));
        }

        Set<Connection> connections = new LinkedHashSet<>();
        for (int i = 1; i < count; i++) {
            connections.add(new Connection(i, i + 1));
        }
        Set<Connection> motif = difficulty == Difficulty.HARD
                ? Set.of(new Connection(1, 2), new Connection(1, 3), new Connection(2, 3),
                        new Connection(2, count), new Connection(3, count))
                : Set.of();
        // Keep insertion order explicit; Set.of iteration order is not reproducible.
        if (difficulty == Difficulty.HARD) {
            connections.add(new Connection(1, 2));
            connections.add(new Connection(1, 3));
            connections.add(new Connection(2, 3));
            connections.add(new Connection(2, count));
            connections.add(new Connection(3, count));
        }

        List<Connection> eligible = new ArrayList<>();
        for (int from = 1; from < count; from++) {
            for (int to = from + 1; to <= count; to++) {
                Connection connection = new Connection(from, to);
                if (!(from == 1 && to == count) && !connections.contains(connection)) {
                    eligible.add(connection);
                }
            }
        }
        for (int i = eligible.size() - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            Connection saved = eligible.get(i);
            eligible.set(i, eligible.get(j));
            eligible.set(j, saved);
        }
        int needed = settings.edgeCount() - connections.size();
        connections.addAll(eligible.subList(0, needed));

        int motifCapacity = difficulty == Difficulty.HARD ? capacity(random, settings) : 0;
        List<Edge> edges = new ArrayList<>();
        for (Connection connection : connections) {
            int value = motif.contains(connection) ? motifCapacity : capacity(random, settings);
            edges.add(new Edge(new EdgeId(edges.size() + 1L),
                    nodes.get(connection.from() - 1), nodes.get(connection.to() - 1), value));
        }
        return new FlowNetwork(nodes, edges, nodes.getFirst(), nodes.getLast());
    }

    private int capacity(Random random, GenerationSettings settings) {
        return settings.minCapacity() + random.nextInt(settings.maxCapacity() - settings.minCapacity() + 1);
    }

    private record Connection(int from, int to) {
    }
}
