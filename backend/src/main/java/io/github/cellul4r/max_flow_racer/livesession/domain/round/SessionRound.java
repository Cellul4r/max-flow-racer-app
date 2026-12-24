package io.github.cellul4r.max_flow_racer.livesession.domain.round;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.ScheduledRound;

/**
 * A round frozen into a session: its number, problem, and time limit copied
 * from the configuration (FR-018), and where it is in its lifecycle. Numbering
 * and time-limit rules belong to the {@code RoundSchedule} that holds it.
 *
 * <p>A PENDING round has no times. Starting it writes its {@link RoundTiming};
 * ending it adds a {@link RoundEnding}. Whether it is counting down, open, or
 * overdue is read from those times at the server time ({@link #stateAt}), so
 * the stored COUNTDOWN or ACTIVE state may lag behind until it is next saved.
 */
public record SessionRound(int roundNumber, long problemId, int timeLimitMinutes, RoundState state,
        Optional<RoundTiming> timing, Optional<RoundEnding> ending) implements ScheduledRound {

    public SessionRound {
        if (problemId <= 0) {
            throw new IllegalArgumentException("Problem ID must be positive");
        }
        if (state == null || timing == null || ending == null) {
            throw new IllegalArgumentException("Round state, timing, and ending must not be null");
        }
        requireTimesMatchState(state, timing, ending);
        timing.ifPresent(times -> requireDeadlineFitsLimit(times, timeLimitMinutes));
        if (timing.isPresent() && ending.isPresent()) {
            requireEndingFitsTimes(timing.get(), ending.get());
        }
    }

    /** A round waiting to be started, as every round of a newly launched session is. */
    public static SessionRound pending(int roundNumber, long problemId, int timeLimitMinutes) {
        return new SessionRound(roundNumber, problemId, timeLimitMinutes, RoundState.PENDING, Optional.empty(),
                Optional.empty());
    }

    public boolean isStarted() {
        return timing.isPresent();
    }

    public boolean isEnded() {
        return ending.isPresent();
    }

    /** Started and not yet ended: counting down, open, or past its deadline but not yet closed. */
    public boolean isRunning() {
        return isStarted() && !isEnded();
    }

    /** The round's real state at the server time, read from its times rather than the stored state. */
    public RoundState stateAt(Instant now) {
        if (isEnded()) {
            return RoundState.ENDED;
        }
        if (!isStarted()) {
            return RoundState.PENDING;
        }
        return timing.get().isCountingDownAt(now) ? RoundState.COUNTDOWN : RoundState.ACTIVE;
    }

    /** True while players may act: running, from the start up to, not at, the deadline (FR-042, FR-049). */
    public boolean isOpenAt(Instant now) {
        return isRunning() && timing.get().isOpenAt(now);
    }

    /**
     * True from the start on, once the countdown is over, whether or not the
     * round has ended since; a player may see the round's graph only from then.
     */
    public boolean hasStartedAt(Instant now) {
        return isStarted() && !timing.get().isCountingDownAt(now);
    }

    /** True when the deadline has passed but the round has not been ended yet (FR-043). */
    public boolean isOverdueAt(Instant now) {
        return isRunning() && timing.get().isOverAt(now);
    }

    /** A copy with its countdown started now. {@code GameSession} decides whether the round may start. */
    public SessionRound start(Instant now) {
        if (isStarted()) {
            throw new IllegalStateException("Round " + roundNumber + " has already started");
        }
        return new SessionRound(roundNumber, problemId, timeLimitMinutes, RoundState.COUNTDOWN,
                Optional.of(RoundTiming.startingAt(now, timeLimitMinutes)), Optional.empty());
    }

    /**
     * A copy of the running round that starts now instead of at the end of its
     * countdown. Once the countdown is over there is nothing left to skip, so
     * the round stays as it is.
     */
    public SessionRound skipCountdown(Instant now) {
        if (!isRunning()) {
            throw new IllegalStateException("Round " + roundNumber + " is not running");
        }
        RoundTiming skipped = timing.get().skippingCountdown(now);
        if (skipped.equals(timing.get())) {
            return this;
        }
        return new SessionRound(roundNumber, problemId, timeLimitMinutes, RoundState.ACTIVE, Optional.of(skipped),
                Optional.empty());
    }

    /**
     * A copy of the running round, ended. From the deadline on, any end is time up at the
     * deadline, because the round was already over then (FR-045); before it,
     * the round ends now for the given reason.
     */
    public SessionRound end(RoundEndReason reason, Instant now) {
        if (!isRunning()) {
            throw new IllegalStateException("Round " + roundNumber + " is not running");
        }
        RoundTiming times = timing.get();
        RoundEnding ending = times.isOverAt(now)
                ? new RoundEnding(times.deadlineAt(), RoundEndReason.TIME_UP)
                : new RoundEnding(now, reason);
        return new SessionRound(roundNumber, problemId, timeLimitMinutes, RoundState.ENDED, timing,
                Optional.of(ending));
    }

    /** PENDING has no times, COUNTDOWN and ACTIVE have times only, and ENDED has times and an ending. */
    private static void requireTimesMatchState(RoundState state, Optional<RoundTiming> timing,
            Optional<RoundEnding> ending) {
        boolean matches = switch (state) {
            case PENDING -> timing.isEmpty() && ending.isEmpty();
            case COUNTDOWN, ACTIVE -> timing.isPresent() && ending.isEmpty();
            case ENDED -> timing.isPresent() && ending.isPresent();
        };
        if (!matches) {
            throw new IllegalArgumentException("A " + state + " round has the wrong times");
        }
    }

    private static void requireDeadlineFitsLimit(RoundTiming times, int timeLimitMinutes) {
        if (!times.deadlineAt().equals(times.startedAt().plus(Duration.ofMinutes(timeLimitMinutes)))) {
            throw new IllegalArgumentException("A round's deadline must be its start plus its time limit");
        }
    }

    /**
     * Time up ends exactly at the deadline. The host may end a round from its
     * countdown on, and everyone can have finished only once it has started;
     * both happen before the deadline.
     */
    private static void requireEndingFitsTimes(RoundTiming times, RoundEnding ending) {
        Instant endedAt = ending.endedAt();
        boolean fits = switch (ending.reason()) {
            case TIME_UP -> endedAt.equals(times.deadlineAt());
            case HOST -> !endedAt.isBefore(times.countdownStartedAt()) && endedAt.isBefore(times.deadlineAt());
            case ALL_FINISHED -> !endedAt.isBefore(times.startedAt()) && endedAt.isBefore(times.deadlineAt());
        };
        if (!fits) {
            throw new IllegalArgumentException("A round's end time does not fit its reason " + ending.reason());
        }
    }
}
