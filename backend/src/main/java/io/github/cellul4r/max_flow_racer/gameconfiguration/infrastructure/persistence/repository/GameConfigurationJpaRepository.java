package io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence.entity.GameConfigurationEntity;

/**
 * Spring Data access to game configurations and their rounds. Every lookup and
 * write is owner-scoped. Callers own the surrounding transaction.
 */
public interface GameConfigurationJpaRepository extends JpaRepository<GameConfigurationEntity, Long> {

    /** Empty for both missing and unowned IDs. Rounds are fetched in the same query. */
    @EntityGraph(attributePaths = "rounds")
    Optional<GameConfigurationEntity> findByIdAndOwnerUserId(long id, long ownerUserId);

    /** The owner's configurations, oldest first, each once, with rounds fetched. */
    @EntityGraph(attributePaths = "rounds")
    List<GameConfigurationEntity> findAllByOwnerUserIdOrderByIdAsc(long ownerUserId);

    /** Removes the owner's configuration and, by cascade, its rounds; returns 1 or 0. */
    long deleteByIdAndOwnerUserId(long id, long ownerUserId);

    /**
     * Atomically sets the revision only if ID, owner, and expected revision all
     * match, in one statement; returns 1 on success and 0 on any mismatch. In
     * PostgreSQL a concurrent update of the same row waits for the row lock and
     * then re-checks the condition, so only one caller can claim a revision.
     * Hibernate's default AUTO flush writes pending changes before this bulk
     * update, and the persistence context is cleared afterwards so later reads
     * see the new revision instead of a stale managed entity.
     */
    @Modifying(clearAutomatically = true)
    @Query("""
            update GameConfigurationEntity c set c.revision = :newRevision
            where c.id = :id and c.ownerUserId = :ownerUserId and c.revision = :expectedRevision
            """)
    int compareAndSetRevision(long id, long ownerUserId, long expectedRevision, long newRevision);
}
