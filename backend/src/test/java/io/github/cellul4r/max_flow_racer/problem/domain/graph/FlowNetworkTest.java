package io.github.cellul4r.max_flow_racer.problem.domain.graph;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FlowNetworkTest {

    private final NodeId source = new NodeId(1);
    private final NodeId middle = new NodeId(2);
    private final NodeId sink = new NodeId(3);
    private final List<NodeId> nodes = List.of(source, middle, sink);
    private final Edge first = new Edge(new EdgeId(1), source, middle, 3);
    private final Edge second = new Edge(new EdgeId(2), middle, sink, 5);
    private final List<Edge> edges = List.of(first, second);

    @Test
    void acceptsNetworkAndPreservesValuesAndOrder() {
        List<NodeId> orderedNodes = List.of(sink, middle, source);
        List<Edge> orderedEdges = List.of(second, first);

        FlowNetwork network = new FlowNetwork(orderedNodes, orderedEdges, source, sink);

        assertAll(
                () -> assertEquals(orderedNodes, network.nodes()),
                () -> assertEquals(orderedEdges, network.edges()),
                () -> assertEquals(source, network.source()),
                () -> assertEquals(sink, network.sink()));
    }

    @Test
    void matchesSourceSinkAndEndpointsByIdentifierValue() {
        Edge edge = new Edge(new EdgeId(3), new NodeId(1), new NodeId(3), 1);

        FlowNetwork network = new FlowNetwork(
                nodes, List.of(edge), new NodeId(1), new NodeId(3));

        assertEquals(List.of(edge), network.edges());
    }

    @Test
    void acceptsEmptyEdgesBeforeProblemSuitabilityValidation() {
        FlowNetwork network = new FlowNetwork(nodes, List.of(), source, sink);

        assertEquals(List.of(), network.edges());
    }

    @Test
    void acceptsEdgesInOppositeDirections() {
        Edge forward = new Edge(new EdgeId(4), source, middle, 3);
        Edge reverse = new Edge(new EdgeId(5), middle, source, 5);
        List<Edge> oppositeEdges = List.of(forward, reverse, second);

        FlowNetwork network = new FlowNetwork(nodes, oppositeEdges, source, sink);

        assertEquals(oppositeEdges, network.edges());
    }

    @Test
    void distinguishesEndpointPairsWithAdjacentLargeIdentifiers() {
        NodeId a = new NodeId(4);
        NodeId b = new NodeId(9_007_199_254_740_992L);
        NodeId c = new NodeId(9_007_199_254_740_993L);
        NodeId d = new NodeId(5);
        List<Edge> distinctEdges = List.of(
                new Edge(new EdgeId(1), a, b, 3),
                new Edge(new EdgeId(2), c, d, 5));

        FlowNetwork network = new FlowNetwork(List.of(a, b, c, d), distinctEdges, a, d);

        assertEquals(distinctEdges, network.edges());
    }

    @Test
    void rejectsNullNodes() {
        assertThrows(IllegalArgumentException.class,
                () -> new FlowNetwork(null, edges, source, sink));
    }

    @Test
    void rejectsEmptyNodes() {
        assertThrows(IllegalArgumentException.class,
                () -> new FlowNetwork(List.of(), edges, source, sink));
    }

    @Test
    void rejectsNullEdges() {
        assertThrows(IllegalArgumentException.class,
                () -> new FlowNetwork(nodes, null, source, sink));
    }

    @Test
    void rejectsNullSource() {
        assertThrows(IllegalArgumentException.class,
                () -> new FlowNetwork(nodes, edges, null, sink));
    }

    @Test
    void rejectsNullSink() {
        assertThrows(IllegalArgumentException.class,
                () -> new FlowNetwork(nodes, edges, source, null));
    }

    @Test
    void rejectsNullNodeEntry() {
        List<NodeId> nodesWithNull = new ArrayList<>(nodes);
        nodesWithNull.add(null);

        assertThrows(IllegalArgumentException.class,
                () -> new FlowNetwork(nodesWithNull, edges, source, sink));
    }

    @Test
    void rejectsNullEdgeEntry() {
        List<Edge> edgesWithNull = new ArrayList<>(edges);
        edgesWithNull.add(null);

        assertThrows(IllegalArgumentException.class,
                () -> new FlowNetwork(nodes, edgesWithNull, source, sink));
    }

    @Test
    void rejectsDuplicateNodeIdentifiers() {
        List<NodeId> duplicateNodes = List.of(source, middle, sink, new NodeId(1));

        assertThrows(IllegalArgumentException.class,
                () -> new FlowNetwork(duplicateNodes, edges, source, sink));
    }

    @Test
    void rejectsEqualSourceAndSinkIdentifiers() {
        assertThrows(IllegalArgumentException.class,
                () -> new FlowNetwork(nodes, edges, source, new NodeId(1)));
    }

    @Test
    void rejectsSourceOutsideNetwork() {
        assertThrows(IllegalArgumentException.class,
                () -> new FlowNetwork(nodes, edges, new NodeId(99), sink));
    }

    @Test
    void rejectsSinkOutsideNetwork() {
        assertThrows(IllegalArgumentException.class,
                () -> new FlowNetwork(nodes, edges, source, new NodeId(99)));
    }

    @Test
    void rejectsEdgeStartOutsideNetwork() {
        Edge outside = new Edge(new EdgeId(99), new NodeId(99), sink, 1);

        assertThrows(IllegalArgumentException.class,
                () -> new FlowNetwork(nodes, List.of(outside), source, sink));
    }

    @Test
    void rejectsEdgeEndOutsideNetwork() {
        Edge outside = new Edge(new EdgeId(99), source, new NodeId(99), 1);

        assertThrows(IllegalArgumentException.class,
                () -> new FlowNetwork(nodes, List.of(outside), source, sink));
    }

    @Test
    void rejectsSelfLoop() {
        Edge loop = new Edge(new EdgeId(8), middle, new NodeId(2), 1);

        assertThrows(IllegalArgumentException.class,
                () -> new FlowNetwork(nodes, List.of(loop), source, sink));
    }

    @Test
    void rejectsDuplicateEdgeIdentifiersWithDifferentEndpoints() {
        Edge duplicateId = new Edge(new EdgeId(1), middle, sink, 5);

        assertThrows(IllegalArgumentException.class,
                () -> new FlowNetwork(nodes, List.of(first, duplicateId), source, sink));
    }

    @Test
    void rejectsDuplicateDirectedEndpointsWithDifferentEdgeIdentifiers() {
        Edge parallel = new Edge(new EdgeId(9), new NodeId(1), new NodeId(2), 5);

        assertThrows(IllegalArgumentException.class,
                () -> new FlowNetwork(nodes, List.of(first, parallel), source, sink));
    }

    @Test
    void copiesInputListsToPreventChangesAfterConstruction() {
        List<NodeId> mutableNodes = new ArrayList<>(nodes);
        List<Edge> mutableEdges = new ArrayList<>(edges);
        FlowNetwork network = new FlowNetwork(mutableNodes, mutableEdges, source, sink);

        mutableNodes.clear();
        mutableEdges.clear();

        assertAll(
                () -> assertEquals(nodes, network.nodes()),
                () -> assertEquals(edges, network.edges()));
    }

    @Test
    void exposesUnmodifiableLists() {
        FlowNetwork network = new FlowNetwork(nodes, edges, source, sink);

        assertAll(
                () -> assertThrows(UnsupportedOperationException.class,
                        () -> network.nodes().add(new NodeId(100))),
                () -> assertThrows(UnsupportedOperationException.class,
                        () -> network.edges().add(new Edge(new EdgeId(10), source, sink, 1))));
    }
}
