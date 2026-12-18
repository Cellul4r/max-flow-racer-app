package io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.entity.AugmentationStepEntity;

/** Spring Data access to saved moves. Callers own the surrounding transaction. Insert and read only. */
public interface AugmentationStepJpaRepository extends JpaRepository<AugmentationStepEntity, Long> {

    /** Every step of the attempt, abandoned ones included, in step-number order. */
    List<AugmentationStepEntity> findByAttemptIdOrderByStepNumber(long attemptId);
}
