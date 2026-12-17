package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository;

import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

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

    /**
     * The round with a shared lock on its row until the transaction ends
     * (PostgreSQL: {@code SELECT ... FOR SHARE}). Shared locks do not wait for
     * each other; updating the row, as ending the round does, waits for them.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    Optional<SessionRoundEntity> findSharedLockById(long id);
}
