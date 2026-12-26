package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.RoundPlace;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.SessionRoundEntity;

/** Spring Data access to a game's rounds. Callers own the surrounding transaction. */
public interface SessionRoundJpaRepository extends JpaRepository<SessionRoundEntity, Long> {

    /** The round's problem and its game's mode, in one query; empty for an unknown round. */
    @Query("""
            SELECT new io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.RoundProblemRow(
                       r.problemId, s.mode)
            FROM SessionRoundEntity r JOIN r.session s
            WHERE r.id = :roundId
            """)
    Optional<RoundProblemRow> findProblemAndMode(long roundId);

    /** Whether the round's game has penalties on, as one column; empty for an unknown round. */
    @Query("SELECT s.penaltiesEnabled FROM SessionRoundEntity r JOIN r.session s WHERE r.id = :roundId")
    Optional<Boolean> findPenaltiesEnabled(long roundId);

    /**
     * The round with a shared lock on its row until the transaction ends
     * (PostgreSQL: {@code SELECT ... FOR SHARE}). Shared locks do not wait for
     * each other; updating the row, as ending the round does, waits for them.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    Optional<SessionRoundEntity> findSharedLockById(long id);

    /**
     * The round with its row locked until the transaction ends (PostgreSQL:
     * {@code SELECT ... FOR NO KEY UPDATE}): ending the round shuts its door.
     * It waits for the attempt saves holding the shared lock
     * ({@link #findSharedLockById}), and saves arriving later wait for it.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SessionRoundEntity> findLockedById(long id);

    /**
     * Which game the round belongs to and its number there, as plain values:
     * no round entity is loaded before the game is locked, so the one loaded
     * afterwards is current.
     */
    @Query("""
            SELECT new io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.RoundPlace(
                       r.session.id, r.roundNumber)
            FROM SessionRoundEntity r
            WHERE r.id = :roundId
            """)
    Optional<RoundPlace> findPlaceById(long roundId);

    /** The ID of round {@code roundNumber} in the participant's game; empty when that game has no such round. */
    @Query("""
            SELECT r.id
            FROM SessionRoundEntity r, ParticipantEntity p
            WHERE p.id = :participantId AND r.session.id = p.sessionId AND r.roundNumber = :roundNumber
            """)
    Optional<Long> findIdOfPlayersRound(long participantId, int roundNumber);

    /** Running rounds past their deadline, the earliest first; V5's partial index on running deadlines serves it. */
    @Query("""
            SELECT new io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.RoundPlace(
                       r.session.id, r.roundNumber)
            FROM SessionRoundEntity r
            WHERE r.state IN (io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundState.COUNTDOWN,
                              io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundState.ACTIVE)
              AND r.deadlineAt <= :now
            ORDER BY r.deadlineAt, r.id
            """)
    List<RoundPlace> findOverdue(Instant now);

    /**
     * Saves ACTIVE for every round stored as COUNTDOWN whose start has come,
     * the same rule as {@code RoundTiming}; returns how many changed. A round
     * being ended holds its row, so this waits for it and then skips it.
     */
    @Modifying
    @Query("""
            UPDATE SessionRoundEntity r
            SET r.state = io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundState.ACTIVE
            WHERE r.state = io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundState.COUNTDOWN
              AND r.startedAt <= :now
            """)
    int activateStarted(Instant now);
}
