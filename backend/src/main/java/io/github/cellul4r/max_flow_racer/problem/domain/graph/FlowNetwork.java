package io.github.cellul4r.max_flow_racer.problem.domain.graph;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public record FlowNetwork(
        List<NodeId> nodes,
        List<Edge> edges,
        NodeId source,
        NodeId sink) {

    public FlowNetwork {
        if (nodes == null || nodes.isEmpty()) {
            throw new IllegalArgumentException("Network nodes must not be null or empty");
        }
        if (edges == null) {
            throw new IllegalArgumentException("Network edges must not be null");
        }
        if (source == null) {
            throw new IllegalArgumentException("Network source must not be null");
        }
        if (sink == null) {
            throw new IllegalArgumentException("Network sink must not be null");
        }

        Set<NodeId> seenNodes = new HashSet<>();
        for (NodeId node : nodes) {
            if (node == null) {
                throw new IllegalArgumentException("Network nodes must not contain null entries");
            }
            if (!seenNodes.add(node)) {
                throw new IllegalArgumentException("Duplicate node ID: " + node.value());
            }
        }

        if (source.equals(sink)) {
            throw new IllegalArgumentException(
                    "Network source and sink must be different: " + source.value());
        }
        if (!seenNodes.contains(source)) {
            throw new IllegalArgumentException(
                    "Source node must belong to the network: " + source.value());
        }
        if (!seenNodes.contains(sink)) {
            throw new IllegalArgumentException(
                    "Sink node must belong to the network: " + sink.value());
        }

        for (Edge edge : edges) {
            if (edge == null) {
                throw new IllegalArgumentException("Network edges must not contain null entries");
            }
            if (!seenNodes.contains(edge.from())) {
                throw new IllegalArgumentException(
                        "Start node of edge '" + edge.id().value()
                                + "' must belong to the network: " + edge.from().value());
            }
            if (!seenNodes.contains(edge.to())) {
                throw new IllegalArgumentException(
                        "End node of edge '" + edge.id().value()
                                + "' must belong to the network: " + edge.to().value());
            }
            if (edge.from().equals(edge.to())) {
                throw new IllegalArgumentException(
                        "Edge '" + edge.id().value()
                                + "' must connect different nodes: " + edge.from().value());
            }
        }

        record EndpointPair(NodeId from, NodeId to) {
        }
        Set<EdgeId> seenEdges = new HashSet<>();
        Set<EndpointPair> seenFromToPairs = new HashSet<>();
        for (Edge edge : edges) {
            if (!seenEdges.add(edge.id())) {
                throw new IllegalArgumentException("Duplicate edge ID: " + edge.id().value());
            }
            EndpointPair pair = new EndpointPair(edge.from(), edge.to());
            if (!seenFromToPairs.add(pair)) {
                throw new IllegalArgumentException(
                        "Duplicate directed connection: " + edge.from().value() + " -> " + edge.to().value());
            }
        }

        nodes = List.copyOf(nodes);
        edges = List.copyOf(edges);
    }
}
