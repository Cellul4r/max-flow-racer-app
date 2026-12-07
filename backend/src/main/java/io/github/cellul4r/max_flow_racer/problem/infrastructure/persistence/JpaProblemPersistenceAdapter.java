package io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence;

import java.util.Optional;

import org.springframework.transaction.annotation.Transactional;

import io.github.cellul4r.max_flow_racer.problem.application.gateway.ProblemRepository;
import io.github.cellul4r.max_flow_racer.problem.domain.SavedProblem;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.repository.GraphProblemJpaRepository;

/**
 * JPA implementation of the saved-problem read gateways. Each read runs in one
 * adapter-owned read-only transaction, because mapping reads the problem's lazy
 * node and edge lists and open-in-view is disabled.
 */
public class JpaProblemPersistenceAdapter implements ProblemRepository {

    private final GraphProblemJpaRepository problems;

    public JpaProblemPersistenceAdapter(GraphProblemJpaRepository problems) {
        if (problems == null) {
            throw new IllegalArgumentException("Problem repository must not be null");
        }
        this.problems = problems;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SavedProblem> findByIdAndOwnerId(long id, long ownerId) {
        return problems.findByIdAndOwnerUserId(id, ownerId).map(GraphProblemEntityMapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<FlowNetwork> findGraph(long problemId) {
        return problems.findById(problemId).map(GraphProblemEntityMapper::toDomain).map(SavedProblem::graph);
    }
}
