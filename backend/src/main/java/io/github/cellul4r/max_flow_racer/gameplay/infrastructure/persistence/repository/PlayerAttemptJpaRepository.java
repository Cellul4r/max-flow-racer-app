package io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.entity.PlayerAttemptEntity;

/**
 * Spring Data access to attempt rows. Callers own the surrounding transaction.
 * The two saves check and change in one statement, so nothing can slip in
 * between: when two saves race, PostgreSQL makes the second wait for the
 * first to commit and then checks its condition again, so it changes no row.
 */
public interface PlayerAttemptJpaRepository extends JpaRepository<PlayerAttemptEntity, Long> {

    Optional<PlayerAttemptEntity> findByRoundIdAndParticipantId(long roundId, long participantId);

    /** Every attempt in the round. */
    List<PlayerAttemptEntity> findByRoundId(long roundId);

    /**
     * Closes the round's attempts in one statement: the i-th participant's
     * attempt gets the i-th status and points. Only an attempt still solving,
     * or already in that status, changes; returns how many did. The revision
     * stays.
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE player_attempts a
            SET status = c.status, completion_points = c.points, updated_at = :now
            FROM unnest(CAST(:participantIds AS bigint[]), CAST(:statuses AS text[]), CAST(:points AS integer[]))
                 AS c(participant_id, status, points)
            WHERE a.round_id = :roundId AND a.participant_id = c.participant_id
              AND (a.status = 'SOLVING' OR a.status = c.status)
            """)
    int closeInRound(long roundId, Long[] participantIds, String[] statuses, Integer[] points, Instant now);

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
