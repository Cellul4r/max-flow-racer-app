package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import java.time.Instant;

import org.springframework.transaction.annotation.Transactional;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.ActiveRoundGateway;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.SessionRoundJpaRepository;

/**
 * Implements gameplay's "is the round open?" from the round's saved times,
 * with the domain's own rule ({@code SessionRound.isOpenAt}): open from the
 * start up to, but not at, the deadline, and never once ended. A plain read
 * with no lock; the round door ({@link JpaRoundDoorAdapter}) guards the save.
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
        if (now == null) {
            throw new IllegalArgumentException("Time must not be null");
        }
        return rounds.findById(roundId)
                .map(GameSessionEntityMapper::toDomain)
                .map(round -> round.isOpenAt(now))
                .orElse(false);
    }
}
