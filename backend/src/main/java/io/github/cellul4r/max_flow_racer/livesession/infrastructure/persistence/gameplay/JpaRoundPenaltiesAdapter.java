package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.gameplay;

import org.springframework.transaction.annotation.Transactional;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundPenaltiesGateway;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.SessionRoundJpaRepository;

/**
 * Tells gameplay whether a round's game has penalties on. The setting is the
 * game's copy, saved at launch, so editing the saved configuration later never
 * changes a game that is being played.
 *
 * <p>Not component-scanned: {@code LiveSessionConfiguration} registers it as
 * the single {@code RoundPenaltiesGateway} bean, like every adapter in this
 * project.
 */
public class JpaRoundPenaltiesAdapter implements RoundPenaltiesGateway {

    private final SessionRoundJpaRepository rounds;

    public JpaRoundPenaltiesAdapter(SessionRoundJpaRepository rounds) {
        if (rounds == null) {
            throw new IllegalArgumentException("Round repository must not be null");
        }
        this.rounds = rounds;
    }

    /** An unknown round has no penalties. */
    @Override
    @Transactional(readOnly = true)
    public boolean hasPenalties(long roundId) {
        return rounds.findPenaltiesEnabled(roundId).orElse(false);
    }
}
