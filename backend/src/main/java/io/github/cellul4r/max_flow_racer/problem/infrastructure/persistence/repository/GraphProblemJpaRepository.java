package io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.entity.GraphProblemEntity;

/**
 * Spring Data access to immutable problem aggregates. Saving a new problem
 * cascades its nodes and edges. Callers own the surrounding transaction.
 */
public interface GraphProblemJpaRepository extends JpaRepository<GraphProblemEntity, Long> {

    /**
     * Empty for both missing and unowned IDs. Nodes and edges load lazily, so
     * read them inside the caller's transaction. They are not fetched with an
     * entity graph because joining two list collections at once makes
     * Hibernate fail with MultipleBagFetchException.
     */
    Optional<GraphProblemEntity> findByIdAndOwnerUserId(long id, long ownerUserId);
}
