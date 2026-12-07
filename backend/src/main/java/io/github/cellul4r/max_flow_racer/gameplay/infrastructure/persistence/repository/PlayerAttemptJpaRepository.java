package io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.entity.PlayerAttemptEntity;

/**
 * Spring Data access to attempt rows. Callers own the surrounding transaction.
 * Both writes check and change in one statement, so nothing can slip in
 * between: when two saves race, PostgreSQL makes the second wait for the
 * first to commit and then checks its condition again, so it changes no row.
 */
public interface PlayerAttemptJpaRepository extends JpaRepository<PlayerAttemptEntity, Long> {

    Optional<PlayerAttemptEntity> findByRoundIdAndParticipantId(long roundId, long participantId);

    /**
     * Inserts the player's first attempt in the round, taking the game from
     * the round; returns 1, or 0 when the player already has an attempt there
     * (or the round does not exist). The casts give nulls their column types.
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO player_attempts (session_id, round_id, participant_id, attempt_revision, head_step_number,
                                         tail_step_number, status, incorrect_final_submissions, verified_finished_at,
                                         created_at, updated_at)
            SELECT r.session_id, r.id, :participantId, :revision, CAST(:head AS integer), CAST(:tail AS integer),
                   :status, :incorrectFinalSubmissions, CAST(:finishedAt AS timestamptz), :now, :now
            FROM session_rounds r
            WHERE r.id = :roundId
            ON CONFLICT (round_id, participant_id) DO NOTHING
            """)
    int insertIfAbsent(long roundId, long participantId, long revision, Integer head, Integer tail, String status,
            int incorrectFinalSubmissions, Instant finishedAt, Instant now);

    /** Moves the attempt on from {@code expectedRevision}; returns 1, or 0 when the stored revision is another. */
    @Modifying
    @Query("""
            UPDATE PlayerAttemptEntity a
            SET a.attemptRevision = :revision, a.headStepNumber = :head, a.tailStepNumber = :tail,
                a.status = :status, a.incorrectFinalSubmissions = :incorrectFinalSubmissions,
                a.verifiedFinishedAt = :finishedAt, a.updatedAt = :now
            WHERE a.roundId = :roundId AND a.participantId = :participantId AND a.attemptRevision = :expectedRevision
            """)
    int updateIfRevision(long roundId, long participantId, long expectedRevision, long revision, Integer head,
            Integer tail, AttemptStatus status, int incorrectFinalSubmissions, Instant finishedAt, Instant now);
}
