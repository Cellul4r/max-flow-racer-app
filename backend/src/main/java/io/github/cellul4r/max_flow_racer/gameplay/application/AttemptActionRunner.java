package io.github.cellul4r.max_flow_racer.gameplay.application;

import java.time.Clock;
import java.time.Instant;
import java.util.function.BiFunction;

import io.github.cellul4r.max_flow_racer.gameplay.application.exception.AttemptNotFoundException;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.InvalidAttemptRequestException;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.RoundClosedException;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.ActiveRoundGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.AttemptKey;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.LoadPlayerAttemptGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundProblem;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundProblemGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.SavePlayerAttemptGateway;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptResult;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.StaleAttemptException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.AttemptCommand;

/**
 * The steps every player action shares, so each use case supplies only its own
 * action: find the player's attempt in the round, or start one from the
 * round's graph and mode on their first action; check that the round is still
 * open at the server time, unless the action is a retry of one the attempt
 * already accepted, which gets its earlier reply even after the round has
 * ended (NFR-012); apply the action; and save the attempt only if the
 * action changed it. The save is conditional on the revision the attempt was
 * loaded at (0 for a new attempt, which inserts it), so a request that lost a
 * race, including another first action, is rejected instead of overwriting the
 * winner (FR-111, NFR-016). A retried action gets its earlier reply from the
 * attempt without a second save (NFR-012). An action that changes nothing,
 * such as Undo before any move, starts nothing in storage.
 */
public final class AttemptActionRunner {
    private final LoadPlayerAttemptGateway loadGateway;
    private final SavePlayerAttemptGateway saveGateway;
    private final RoundProblemGateway roundProblems;
    private final ActiveRoundGateway rounds;
    private final Clock clock;

    public AttemptActionRunner(LoadPlayerAttemptGateway loadGateway, SavePlayerAttemptGateway saveGateway,
            RoundProblemGateway roundProblems, ActiveRoundGateway rounds, Clock clock) {
        if (loadGateway == null || saveGateway == null || roundProblems == null || rounds == null
                || clock == null) {
            throw new IllegalArgumentException("Attempt action dependencies must not be null");
        }
        this.loadGateway = loadGateway;
        this.saveGateway = saveGateway;
        this.roundProblems = roundProblems;
        this.rounds = rounds;
        this.clock = clock;
    }

    /**
     * Runs {@code action} on the participant's attempt in the round. The
     * action receives the attempt and the server time, and calls one of the
     * attempt's methods with {@code command}, whose own guards and rules
     * decide what changes. The runner reads the command only to recognise a
     * retry once the round has closed.
     */
    public <R extends AttemptResult> R run(long participantId, long roundId, AttemptCommand command,
            BiFunction<PlayerAttempt, Instant, R> action) {
        if (command == null || action == null) {
            throw new IllegalArgumentException("Command and action must not be null");
        }
        requirePositive(participantId, "Participant ID");
        requirePositive(roundId, "Round ID");
        AttemptKey key = new AttemptKey(roundId, participantId);
        PlayerAttempt attempt = loadOrStart(key);
        Instant now = clock.instant();
        if (!rounds.isOpen(roundId, now) && !attempt.hasAccepted(command)) {
            throw new RoundClosedException();
        }
        long loadedRevision = attempt.revision();
        R reply = action.apply(attempt, now);
        if (attempt.revision() != loadedRevision
                && !saveGateway.saveIfRevisionMatches(key, loadedRevision, attempt)) {
            throw new StaleAttemptException();
        }
        return reply;
    }

    /** The saved attempt, or a new one from the round's graph and mode; an unknown round is not found. */
    private PlayerAttempt loadOrStart(AttemptKey key) {
        return loadGateway.findByKey(key).orElseGet(() -> {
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
