package io.github.cellul4r.max_flow_racer.problem.domain.residual;

import io.github.cellul4r.max_flow_racer.problem.domain.graph.Edge;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ResidualNetworkFactoryTest {

    private final ResidualNetworkFactory factory = new ResidualNetworkFactory();
    private final NodeId source = new NodeId(1);
    private final NodeId sink = new NodeId(3);

    @ParameterizedTest
    @ValueSource(ints = {1, 5, Integer.MAX_VALUE})
    void createsForwardAndBackwardEdgesWithInitialCapacities(int capacity) {
        EdgeId edgeId = new EdgeId(Long.MAX_VALUE);
        Edge original = new Edge(edgeId, source, sink, capacity);
        FlowNetwork network = new FlowNetwork(List.of(source, sink), List.of(original), source, sink);

        List<ResidualEdge> result = factory.createInitialEdges(network);

        assertEquals(List.of(
                new ResidualEdge(new ResidualEdgeId(edgeId, ResidualDirection.FORWARD),
                        source, sink, capacity),
                new ResidualEdge(new ResidualEdgeId(edgeId, ResidualDirection.BACKWARD),
                        sink, source, 0)), result);
    }

    @Test
    void rejectsNullNetwork() {
        assertThrows(IllegalArgumentException.class, () -> factory.createInitialEdges(null));
    }

    @Test
    void returnsEmptyImmutableListForNetworkWithoutEdges() {
        FlowNetwork network = new FlowNetwork(List.of(source, sink), List.of(), source, sink);

        List<ResidualEdge> result = factory.createInitialEdges(network);

        assertAll(
                () -> assertEquals(List.of(), result),
                () -> assertThrows(UnsupportedOperationException.class,
                        () -> result.add(new ResidualEdge(
                                new ResidualEdgeId(new EdgeId(10), ResidualDirection.FORWARD),
                                source, sink, 1))));
    }

    @Test
    void preservesOriginalEdgeOrderWithForwardBeforeBackward() {
        NodeId middle = new NodeId(2);
        EdgeId firstId = new EdgeId(1);
        EdgeId secondId = new EdgeId(2);
        Edge first = new Edge(firstId, source, middle, 3);
        Edge second = new Edge(secondId, middle, sink, 7);
        FlowNetwork network = new FlowNetwork(
                List.of(source, middle, sink), List.of(second, first), source, sink);

        List<ResidualEdge> result = factory.createInitialEdges(network);

        assertEquals(List.of(
                new ResidualEdge(new ResidualEdgeId(secondId, ResidualDirection.FORWARD),
                        middle, sink, 7),
                new ResidualEdge(new ResidualEdgeId(secondId, ResidualDirection.BACKWARD),
                        sink, middle, 0),
                new ResidualEdge(new ResidualEdgeId(firstId, ResidualDirection.FORWARD),
                        source, middle, 3),
                new ResidualEdge(new ResidualEdgeId(firstId, ResidualDirection.BACKWARD),
                        middle, source, 0)), result);
    }

    @Test
    void keepsResidualEdgesSeparateWhenOriginalEdgesHaveOppositeDirections() {
        EdgeId outgoingId = new EdgeId(7);
        EdgeId incomingId = new EdgeId(6);
        FlowNetwork network = new FlowNetwork(List.of(source, sink), List.of(
                new Edge(outgoingId, source, sink, 3),
                new Edge(incomingId, sink, source, 5)), source, sink);

        List<ResidualEdge> result = factory.createInitialEdges(network);

        assertEquals(List.of(
                new ResidualEdge(new ResidualEdgeId(outgoingId, ResidualDirection.FORWARD),
                        source, sink, 3),
                new ResidualEdge(new ResidualEdgeId(outgoingId, ResidualDirection.BACKWARD),
                        sink, source, 0),
                new ResidualEdge(new ResidualEdgeId(incomingId, ResidualDirection.FORWARD),
                        sink, source, 5),
                new ResidualEdge(new ResidualEdgeId(incomingId, ResidualDirection.BACKWARD),
                        source, sink, 0)), result);
    }

    @Test
    void returnsUnmodifiableList() {
        Edge original = new Edge(new EdgeId(1), source, sink, 5);
        FlowNetwork network = new FlowNetwork(List.of(source, sink), List.of(original), source, sink);
        List<ResidualEdge> result = factory.createInitialEdges(network);

        assertAll(
                () -> assertThrows(UnsupportedOperationException.class,
                        () -> result.add(result.get(0))),
                () -> assertThrows(UnsupportedOperationException.class,
                        () -> result.remove(0)),
                () -> assertThrows(UnsupportedOperationException.class,
                        () -> result.set(0, result.get(1))),
                () -> assertThrows(UnsupportedOperationException.class, result::clear));
    }

    @Test
    void preservesOriginalNetwork() {
        Edge original = new Edge(new EdgeId(1), source, sink, 5);
        FlowNetwork network = new FlowNetwork(List.of(sink, source), List.of(original), source, sink);

        factory.createInitialEdges(network);

        assertAll(
                () -> assertEquals(List.of(sink, source), network.nodes()),
                () -> assertEquals(List.of(original), network.edges()),
                () -> assertEquals(source, network.source()),
                () -> assertEquals(sink, network.sink()));
    }

    @Test
    void repeatedCallsDoNotAccumulateEdgesOrChangeEarlierResults() {
        EdgeId edgeId = new EdgeId(1);
        FlowNetwork firstNetwork = new FlowNetwork(List.of(source, sink),
                List.of(new Edge(edgeId, source, sink, 3)), source, sink);
        FlowNetwork secondNetwork = new FlowNetwork(List.of(source, sink),
                List.of(new Edge(edgeId, source, sink, 8)), source, sink);

        List<ResidualEdge> firstResult = factory.createInitialEdges(firstNetwork);
        List<ResidualEdge> secondResult = factory.createInitialEdges(secondNetwork);

        assertAll(
                () -> assertEquals(List.of(
                        new ResidualEdge(new ResidualEdgeId(edgeId, ResidualDirection.FORWARD),
                                source, sink, 3),
                        new ResidualEdge(new ResidualEdgeId(edgeId, ResidualDirection.BACKWARD),
                                sink, source, 0)), firstResult),
                () -> assertEquals(List.of(
                        new ResidualEdge(new ResidualEdgeId(edgeId, ResidualDirection.FORWARD),
                                source, sink, 8),
                        new ResidualEdge(new ResidualEdgeId(edgeId, ResidualDirection.BACKWARD),
                                sink, source, 0)), secondResult));
    }
}
