package io.github.cellul4r.max_flow_racer.livesession.domain;

import java.time.Instant;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;

/**
 * One player's line in a round's results: how their attempt closed, the
 * points it earned, when they finished, how many wrong final answers they
 * gave (FR-083; 0 without an attempt), and their rank. Players with the same
 * points and the same finish share a rank (owner, 2026-12-15).
 */
public record PlayerRoundResult(long participantId, AttemptStatus status, int points, Optional<Instant> finishedAt,
        int incorrectFinalSubmissions, int rank) {

    public PlayerRoundResult {
        if (participantId <= 0) {
            throw new IllegalArgumentException("Participant ID must be positive");
        }
        if (status == null || finishedAt == null) {
            throw new IllegalArgumentException("Status and finish time must not be null");
        }
        if (status == AttemptStatus.SOLVING) {
            throw new IllegalArgumentException("An ended round has no attempt still solving");
        }
        if (finishedAt.isPresent() != (status == AttemptStatus.VERIFIED_FINISHED)) {
            throw new IllegalArgumentException("Only a verified finish has a finish time, and it must have one");
        }
        if (points < 0 || points > RoundScoring.MAX_POINTS) {
            throw new IllegalArgumentException("Points must be between 0 and " + RoundScoring.MAX_POINTS);
        }
        if (status != AttemptStatus.VERIFIED_FINISHED && points != 0) {
            throw new IllegalArgumentException("Only a verified finish earns points");
        }
        if (incorrectFinalSubmissions < 0) {
            throw new IllegalArgumentException("Incorrect final submissions must not be negative");
        }
        if (rank < 1) {
            throw new IllegalArgumentException("Rank must be at least 1");
        }
    }

    /** True for a verified finish. */
    public boolean finished() {
        return status == AttemptStatus.VERIFIED_FINISHED;
    }
}
