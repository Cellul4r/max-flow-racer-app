package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.gameplay;

import java.time.Instant;
import java.util.Optional;

import org.springframework.transaction.annotation.Transactional;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.ActiveRoundGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.GameSessionEntityMapper;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.SessionRoundJpaRepository;

/**
 * Implements gameplay's round clock from the round's saved times, with the
 * domain's own rules: "is the round open?" ({@code SessionRound.isOpenAt}) is
 * true from the start up to, but not at, the deadline, and never once ended;
 * "has it started?" ({@code SessionRound.hasStartedAt}) is true once the
 * countdown is over, ended or not. Plain reads with no lock; the round door
 * ({@link JpaRoundDoorAdapter}) guards the save.
 *
 * <p>Not component-scanned: {@code LiveSessionConfiguration} registers it as
 * the single {@code ActiveRoundGateway} bean, like every adapter in this
 * project.
 */
public class JpaActiveRoundAdapter implements ActiveRoundGateway {

    private final SessionRoundJpaRepository rounds;

    public JpaActiveRoundAdapter(SessionRoundJpaRepository rounds) {
        if (rounds == null) {
            throw new IllegalArgumentException("Round repository must not be null");
        }
        this.rounds = rounds;
    }

    /** An unknown round is not open. */
    @Override
    @Transactional(readOnly = true)
    public boolean isOpen(long roundId, Instant now) {
        requireTime(now);
        return findRound(roundId).map(round -> round.isOpenAt(now)).orElse(false);
    }

    /** An unknown round has not started. */
    @Override
    @Transactional(readOnly = true)
    public boolean hasStarted(long roundId, Instant now) {
        requireTime(now);
        return findRound(roundId).map(round -> round.hasStartedAt(now)).orElse(false);
    }

    private Optional<SessionRound> findRound(long roundId) {
        return rounds.findById(roundId).map(GameSessionEntityMapper::toDomain);
    }

    private static void requireTime(Instant now) {
        if (now == null) {
            throw new IllegalArgumentException("Time must not be null");
        }
    }
}
