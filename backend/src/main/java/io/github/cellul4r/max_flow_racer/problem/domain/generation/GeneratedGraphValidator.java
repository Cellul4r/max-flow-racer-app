package io.github.cellul4r.max_flow_racer.problem.domain.generation;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.CancellationCertificate;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.CancellationCertifier;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.ReferenceAnalysis;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.ReferenceFlowAnalyzer;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.CancellationPolicy;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.GenerationSettings;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.Edge;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

final class GeneratedGraphValidator {
    private final ReferenceFlowAnalyzer analyzer = new ReferenceFlowAnalyzer();
    private final CancellationCertifier certifier = new CancellationCertifier();

    Optional<CandidateAssessment> assess(FlowNetwork graph, Difficulty difficulty) {
        if (difficulty == null || !hasValidStructure(graph, difficulty.settings())) {
            return Optional.empty();
        }
        GenerationSettings settings = difficulty.settings();
        ReferenceAnalysis analysis = analyzer.analyze(graph);
        if (!acceptsAnalysis(settings, analysis)) {
            return Optional.empty();
        }
        Optional<CancellationCertificate> certificate = Optional.empty();
        if (settings.cancellationPolicy() == CancellationPolicy.CERTIFIED_TRAP) {
            certificate = certifier.find(graph, analysis);
            if (certificate.isEmpty()) {
                return Optional.empty();
            }
        }
        return Optional.of(new CandidateAssessment(analysis, certificate));
    }

    boolean acceptsAnalysis(GenerationSettings settings, ReferenceAnalysis analysis) {
        int count = analysis.augmentationCount();
        if (count < settings.minAugmentations() || count > settings.maxAugmentations()) {
            return false;
        }
        return settings.cancellationPolicy() != CancellationPolicy.REFERENCE_FORWARD_ONLY
                || !analysis.usesBackwardEdges();
    }

    boolean hasValidStructure(FlowNetwork graph, GenerationSettings settings) {
        if (graph == null || graph.nodes().size() != settings.nodeCount()
                || graph.edges().size() != settings.edgeCount()) {
            return false;
        }
        Map<NodeId, List<NodeId>> outgoing = new HashMap<>();
        Map<NodeId, List<NodeId>> incoming = new HashMap<>();
        Map<NodeId, Integer> indegree = new HashMap<>();
        for (NodeId node : graph.nodes()) {
            outgoing.put(node, new ArrayList<>());
            incoming.put(node, new ArrayList<>());
            indegree.put(node, 0);
        }
        for (Edge edge : graph.edges()) {
            if (edge.capacity() < settings.minCapacity() || edge.capacity() > settings.maxCapacity()
                    || (edge.from().equals(graph.source()) && edge.to().equals(graph.sink()))) {
                return false;
            }
            outgoing.get(edge.from()).add(edge.to());
            incoming.get(edge.to()).add(edge.from());
            indegree.compute(edge.to(), (node, value) -> value + 1);
        }
        ArrayDeque<NodeId> queue = new ArrayDeque<>();
        for (NodeId node : graph.nodes()) {
            if (indegree.get(node) == 0) {
                queue.add(node);
            }
        }
        int visited = 0;
        while (!queue.isEmpty()) {
            NodeId node = queue.remove();
            visited++;
            for (NodeId next : outgoing.get(node)) {
                if (indegree.compute(next, (key, value) -> value - 1) == 0) {
                    queue.add(next);
                }
            }
        }
        return visited == graph.nodes().size()
                && reachable(graph.source(), outgoing).size() == graph.nodes().size()
                && reachable(graph.sink(), incoming).size() == graph.nodes().size();
    }

    private Set<NodeId> reachable(NodeId start, Map<NodeId, List<NodeId>> connections) {
        Set<NodeId> visited = new HashSet<>();
        ArrayDeque<NodeId> queue = new ArrayDeque<>();
        visited.add(start);
        queue.add(start);
        while (!queue.isEmpty()) {
            for (NodeId next : connections.get(queue.remove())) {
                if (visited.add(next)) {
                    queue.add(next);
                }
            }
        }
        return visited;
    }
}
