package io.github.cellul4r.max_flow_racer.gameplay.application;

import java.time.Clock;

import io.github.cellul4r.max_flow_racer.gameplay.application.exception.AttemptNotFoundException;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.InvalidAttemptRequestException;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.RoundNotStartedException;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.ActiveRoundGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.AttemptKey;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.LoadPlayerAttemptGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundPenaltiesGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundProblem;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundProblemGateway;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;

/**
 * Gives the player back their exact position in a round after a refresh or
 * "Reload to continue" (NFR-009, FR-103). Before their first action it shows
 * the round's starting state and stores nothing; it has no save gateway, so
 * reading never changes an attempt. The round must have started at the server
 * time, so nobody sees the graph during the countdown; once started, the read
 * still works after the round ends, so a reload shows the final position.
 */
public final class GetPlayerAttemptUseCase {
    private final LoadPlayerAttemptGateway attempts;
    private final RoundProblemGateway roundProblems;
    private final ActiveRoundGateway rounds;
    private final RoundPenaltiesGateway penalties;
    private final Clock clock;

    public GetPlayerAttemptUseCase(LoadPlayerAttemptGateway attempts, RoundProblemGateway roundProblems,
            ActiveRoundGateway rounds, RoundPenaltiesGateway penalties, Clock clock) {
        if (attempts == null || roundProblems == null || rounds == null || penalties == null || clock == null) {
            throw new IllegalArgumentException("Attempt read dependencies must not be null");
        }
        this.attempts = attempts;
        this.roundProblems = roundProblems;
        this.rounds = rounds;
        this.penalties = penalties;
        this.clock = clock;
    }

    public PlayerAttemptView execute(long participantId, long roundId) {
        requirePositive(participantId, "Participant ID");
        requirePositive(roundId, "Round ID");
        if (!rounds.hasStarted(roundId, clock.instant())) {
            throw new RoundNotStartedException();
        }
        PlayerAttempt attempt = savedOrStarting(new AttemptKey(roundId, participantId));
        return PlayerAttemptView.of(attempt, penalties.hasPenalties(roundId));
    }

    /** The saved attempt, or the round's starting state, which is not saved; an unknown round is not found. */
    private PlayerAttempt savedOrStarting(AttemptKey key) {
        return attempts.findByKey(key).orElseGet(() -> {
            RoundProblem round = roundProblems.find(key.roundId()).orElseThrow(AttemptNotFoundException::new);
            return PlayerAttempt.start(round.network(), round.mode());
        });
    }

    private static void requirePositive(long id, String name) {
        if (id <= 0) {
            throw new InvalidAttemptRequestException(name + " must be positive");
        }
    }
}
