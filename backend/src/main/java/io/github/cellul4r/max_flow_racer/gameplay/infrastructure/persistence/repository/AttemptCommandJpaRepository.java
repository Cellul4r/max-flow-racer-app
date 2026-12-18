package io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.entity.AttemptCommandEntity;

/** Spring Data access to accepted actions. Callers own the surrounding transaction. Insert and read only. */
public interface AttemptCommandJpaRepository extends JpaRepository<AttemptCommandEntity, Long> {

    /** Every accepted action of the attempt, in the order accepted. */
    List<AttemptCommandEntity> findByAttemptIdOrderByResultingRevision(long attemptId);
}
