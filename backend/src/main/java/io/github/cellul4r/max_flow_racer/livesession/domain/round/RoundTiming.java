package io.github.cellul4r.max_flow_racer.livesession.domain.round;

import java.time.Duration;
import java.time.Instant;

/**
 * The three server times written when the host starts a round: the countdown
 * starts, the round starts {@link #COUNTDOWN} later, and it runs until the
 * deadline (FR-039, FR-042). Whether a round is counting down, open, or over
 * is read from these times and the server clock, so nothing has to update
 * the round every second.
 */
public record RoundTiming(Instant countdownStartedAt, Instant startedAt, Instant deadlineAt) {

    /**
     * The fixed "get ready" countdown before every round (owner, 2026-12-07).
     * Saved rounds keep their own times, so changing it never breaks them.
     */
    public static final Duration COUNTDOWN = Duration.ofSeconds(5);

    public RoundTiming {
        if (countdownStartedAt == null || startedAt == null || deadlineAt == null) {
            throw new IllegalArgumentException("Round times must not be null");
        }
        if (!startedAt.isAfter(countdownStartedAt)) {
            throw new IllegalArgumentException("A round must start after its countdown starts");
        }
        if (!deadlineAt.isAfter(startedAt)) {
            throw new IllegalArgumentException("A round's deadline must be after its start");
        }
    }

    /** The times of a round whose countdown starts now and that runs for the time limit after it. */
    public static RoundTiming startingAt(Instant now, int timeLimitMinutes) {
        if (now == null) {
            throw new IllegalArgumentException("Start time must not be null");
        }
        if (timeLimitMinutes <= 0) {
            throw new IllegalArgumentException("Time limit must be positive");
        }
        Instant startedAt = now.plus(COUNTDOWN);
        return new RoundTiming(now, startedAt, startedAt.plus(Duration.ofMinutes(timeLimitMinutes)));
    }

    /** True before the round starts. */
    boolean isCountingDownAt(Instant now) {
        return now.isBefore(startedAt);
    }

    /** True from the start up to, but not at, the deadline. */
    boolean isOpenAt(Instant now) {
        return !isCountingDownAt(now) && now.isBefore(deadlineAt);
    }

    /** True from the deadline on. */
    boolean isOverAt(Instant now) {
        return !now.isBefore(deadlineAt);
    }
}
