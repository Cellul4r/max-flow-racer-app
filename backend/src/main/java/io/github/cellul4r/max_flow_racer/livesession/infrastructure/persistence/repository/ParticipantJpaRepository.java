package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.ParticipantEntity;

/**
 * Spring Data access to players' seats. Callers own the surrounding
 * transaction. Changes are conditional updates that check and change in one
 * statement, so nothing can slip in between a read and a write.
 */
public interface ParticipantJpaRepository extends JpaRepository<ParticipantEntity, Long> {

    /** The session's active seats in join order, oldest first; equal join times come in ID order. */
    List<ParticipantEntity> findBySessionIdAndRemovedAtIsNullOrderByJoinedAtAscIdAsc(long sessionId);

    /**
     * The seat with this token digest, if it still works: the player has not
     * been removed, and their game is unfinished or ended after
     * {@code gamesEndedAfter} ({@code SeatLifetime}). The only lookup by
     * token, so no caller can skip that rule.
     */
    @Query("""
            SELECT p FROM ParticipantEntity p JOIN GameSessionEntity s ON s.id = p.sessionId
            WHERE p.seatTokenDigest = :seatTokenDigest AND p.removedAt IS NULL
              AND (s.endedAt IS NULL OR s.endedAt > :gamesEndedAfter)
            """)
    Optional<ParticipantEntity> findWorkingSeat(String seatTokenDigest, Instant gamesEndedAfter);

    /** Changes an active seat's avatar; returns 0 when the seat is missing or removed. */
    @Modifying
    @Query("UPDATE ParticipantEntity p SET p.avatar = :avatar WHERE p.id = :id AND p.removedAt IS NULL")
    int changeActiveAvatar(long id, Avatar avatar);

    /** Marks an active seat of the session as removed; returns 1 when it did, 0 when there was none. */
    @Modifying
    @Query("""
            UPDATE ParticipantEntity p SET p.removedAt = :removedAt
            WHERE p.id = :id AND p.sessionId = :sessionId AND p.removedAt IS NULL
            """)
    int markRemoved(long sessionId, long id, Instant removedAt);

    /** How many players of the session have not been removed. */
    int countBySessionIdAndRemovedAtIsNull(long sessionId);
}
