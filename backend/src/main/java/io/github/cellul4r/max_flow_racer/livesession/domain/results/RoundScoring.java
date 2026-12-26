package io.github.cellul4r.max_flow_racer.livesession.domain.results;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundTiming;

/**
 * The points a verified finish earns (owner, 2026-12-03; FR-077 to FR-080):
 * round(1000 x time left / time limit), minus 50 for each wrong final answer
 * up to 250 when the game has penalties on, and never below 0. Guided Mode
 * games never have penalties on ({@code GameSettings}, FR-013, FR-079).
 * Players who did not finish earn 0; {@link RoundResults} decides that.
 */
public final class RoundScoring {

    public static final int MAX_POINTS = 1000;
    public static final int PENALTY_PER_INCORRECT_FINAL = 50;
    public static final int MAX_PENALTY = 250;

    private RoundScoring() {
    }

    /** Points for a finish from the round's start up to its deadline. */
    public static int points(RoundTiming timing, Instant finishedAt, int incorrectFinals, boolean penaltiesEnabled) {
        requireFinishInsideRound(timing, finishedAt);
        if (incorrectFinals < 0) {
            throw new IllegalArgumentException("Incorrect final answers must not be negative");
        }
        int timePoints = roundedShare(timeLeft(timing, finishedAt), timeLimit(timing));
        return Math.max(0, timePoints - penalty(incorrectFinals, penaltiesEnabled));
    }

    private static void requireFinishInsideRound(RoundTiming timing, Instant finishedAt) {
        if (timing == null || finishedAt == null) {
            throw new IllegalArgumentException("Round times and finish time must not be null");
        }
        if (finishedAt.isBefore(timing.startedAt()) || finishedAt.isAfter(timing.deadlineAt())) {
            throw new IllegalArgumentException("A finish must be between the round's start and its deadline");
        }
    }

    /** Microseconds, the precision PostgreSQL keeps. */
    private static long timeLeft(RoundTiming timing, Instant finishedAt) {
        return ChronoUnit.MICROS.between(finishedAt, timing.deadlineAt());
    }

    private static long timeLimit(RoundTiming timing) {
        return ChronoUnit.MICROS.between(timing.startedAt(), timing.deadlineAt());
    }

    /** MAX_POINTS x left / limit, rounded half up in whole numbers, so no floating-point error creeps in. */
    private static int roundedShare(long left, long limit) {
        long twiceLimit = Math.multiplyExact(2L, limit);
        return (int) ((Math.multiplyExact(2L * MAX_POINTS, left) + limit) / twiceLimit);
    }

    private static int penalty(int incorrectFinals, boolean penaltiesEnabled) {
        if (!penaltiesEnabled) {
            return 0;
        }
        int countedFinals = Math.min(incorrectFinals, MAX_PENALTY / PENALTY_PER_INCORRECT_FINAL);
        return countedFinals * PENALTY_PER_INCORRECT_FINAL;
    }
}
