package io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.entity.GraphProblemEntity;

/**
 * Spring Data access to immutable problem aggregates. Saving a new problem
 * cascades its nodes and edges. Callers own the surrounding transaction.
 */
public interface GraphProblemJpaRepository extends JpaRepository<GraphProblemEntity, Long> {
}
