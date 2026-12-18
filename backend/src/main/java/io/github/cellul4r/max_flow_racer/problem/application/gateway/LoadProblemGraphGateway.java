package io.github.cellul4r.max_flow_racer.problem.application.gateway;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

/**
 * Reads the graph of any saved problem, whoever owns it. Players solve the
 * problem of a round they joined without owning it, so this read has no owner
 * check; it gives only the graph, never the owner or the reference maximum
 * flow. Host-only reads stay in {@link LoadProblemGateway}.
 */
public interface LoadProblemGraphGateway {

    /** The problem's graph in stored node and edge order; empty when no such problem exists. */
    Optional<FlowNetwork> findGraph(long problemId);
}
