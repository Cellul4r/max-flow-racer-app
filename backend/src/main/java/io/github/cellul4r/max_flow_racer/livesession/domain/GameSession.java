package io.github.cellul4r.max_flow_racer.livesession.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;

/**
 * A saved live session with its frozen settings and rounds (FR-018). The
 * source configuration is empty once that configuration has been deleted;
 * the session and its problems stay. The checks guard technical integrity.
 *
 * <p>The host runs the rounds one at a time and in order: LOBBY -> IN_ROUND
 * <-> BETWEEN_ROUNDS -> FINISHED. Like {@link Lobby}, the rules answer with a
 * {@link RoundControlRefusal} first ({@link #refusalToStart},
 * {@link #refusalToEnd}), so the caller can turn it into a message before it
 * calls {@link #startRound} or {@link #endRound}.
 */
public record GameSession(
        long id,
        long hostId,
        OptionalLong sourceConfigurationId,
        JoinCode joinCode,
        GameSettings settings,
        SessionState state,
        Instant launchedAt,
        RoundSchedule<SessionRound> schedule) {

    public GameSession {
        if (id <= 0) {
            throw new IllegalArgumentException("Session ID must be positive");
        }
        if (hostId <= 0) {
            throw new IllegalArgumentException("Host ID must be positive");
        }
        if (sourceConfigurationId == null
                || (sourceConfigurationId.isPresent() && sourceConfigurationId.getAsLong() <= 0)) {
            throw new IllegalArgumentException("Source configuration ID must be empty or positive");
        }
        if (joinCode == null || settings == null || state == null || launchedAt == null || schedule == null) {
            throw new IllegalArgumentException("Session values must not be null");
        }
        requireRoundsStartInOrder(schedule.rounds());
        requireRunningRoundOnlyInRound(state, schedule.rounds());
    }

    /** The frozen rounds in order, as an unmodifiable list. */
    public List<SessionRound> rounds() {
        return schedule.rounds();
    }

    /** The round that has started and not yet ended, if any. */
    public Optional<SessionRound> runningRound() {
        return rounds().stream().filter(SessionRound::isRunning).findFirst();
    }

    /**
     * When the game finished: the end of its last round, once FINISHED
     * (FR-047). Derived from the rounds, so the two can never disagree.
     */
    public Optional<Instant> endedAt() {
        if (state != SessionState.FINISHED) {
            return Optional.empty();
        }
        return rounds().getLast().ending().map(RoundEnding::endedAt);
    }

    /** Why the host may not start this round now; empty when they may (FR-035, FR-047). */
    public Optional<RoundControlRefusal> refusalToStart(int roundNumber, int activePlayers) {
        if (activePlayers < 0) {
            throw new IllegalArgumentException("Active players must not be negative");
        }
        if (findRound(roundNumber).isEmpty()) {
            return Optional.of(RoundControlRefusal.NO_SUCH_ROUND);
        }
        if (state == SessionState.FINISHED) {
            return Optional.of(RoundControlRefusal.GAME_FINISHED);
        }
        if (state == SessionState.IN_ROUND) {
            return Optional.of(RoundControlRefusal.ROUND_RUNNING);
        }
        if (!isNextRound(roundNumber)) {
            return Optional.of(RoundControlRefusal.NOT_NEXT_ROUND);
        }
        if (activePlayers == 0) {
            return Optional.of(RoundControlRefusal.NO_PLAYERS);
        }
        return Optional.empty();
    }

    /** Starts the round's countdown now; the game is then in a round. */
    public GameSession startRound(int roundNumber, int activePlayers, Instant now) {
        refuseIfAny(refusalToStart(roundNumber, activePlayers));
        SessionRound started = findRound(roundNumber).orElseThrow().start(now);
        return with(replaced(started), SessionState.IN_ROUND);
    }

    /** Why this round cannot be ended now; empty while it is running. */
    public Optional<RoundControlRefusal> refusalToEnd(int roundNumber) {
        Optional<SessionRound> round = findRound(roundNumber);
        if (round.isEmpty()) {
            return Optional.of(RoundControlRefusal.NO_SUCH_ROUND);
        }
        if (!round.get().isStarted()) {
            return Optional.of(RoundControlRefusal.ROUND_NOT_STARTED);
        }
        if (round.get().isEnded()) {
            return Optional.of(RoundControlRefusal.ROUND_ALREADY_ENDED);
        }
        return Optional.empty();
    }

    /**
     * Ends the running round (see {@link SessionRound} for an end after the
     * deadline). The game waits between rounds, or is finished after its last
     * round (FR-047).
     */
    public GameSession endRound(int roundNumber, RoundEndReason reason, Instant now) {
        refuseIfAny(refusalToEnd(roundNumber));
        if (reason == null || now == null) {
            throw new IllegalArgumentException("End reason and time must not be null");
        }
        List<SessionRound> rounds = replaced(findRound(roundNumber).orElseThrow().end(reason, now));
        boolean roundsLeft = rounds.stream().anyMatch(round -> !round.isStarted());
        return with(rounds, roundsLeft ? SessionState.BETWEEN_ROUNDS : SessionState.FINISHED);
    }

    private Optional<SessionRound> findRound(int roundNumber) {
        return rounds().stream().filter(round -> round.roundNumber() == roundNumber).findFirst();
    }

    /** The next round is the first one that has not started. */
    private boolean isNextRound(int roundNumber) {
        return rounds().stream()
                .filter(round -> !round.isStarted())
                .findFirst()
                .map(round -> round.roundNumber() == roundNumber)
                .orElse(false);
    }

    /** The rounds with this one in place of the round of the same number. */
    private List<SessionRound> replaced(SessionRound changed) {
        List<SessionRound> rounds = new ArrayList<>(rounds());
        rounds.set(changed.roundNumber() - 1, changed);
        return rounds;
    }

    private GameSession with(List<SessionRound> rounds, SessionState newState) {
        return new GameSession(id, hostId, sourceConfigurationId, joinCode, settings, newState, launchedAt,
                new RoundSchedule<>(rounds));
    }

    private static void refuseIfAny(Optional<RoundControlRefusal> refusal) {
        if (refusal.isPresent()) {
            throw new IllegalStateException(refusal.get().message());
        }
    }

    /** Every round before a started round has ended: rounds start in order, and at most one runs. */
    private static void requireRoundsStartInOrder(List<SessionRound> rounds) {
        for (int later = 1; later < rounds.size(); later++) {
            if (rounds.get(later).isStarted() && !rounds.get(later - 1).isEnded()) {
                throw new IllegalArgumentException("Round " + rounds.get(later).roundNumber()
                        + " cannot start before round " + rounds.get(later - 1).roundNumber() + " has ended");
            }
        }
    }

    private static void requireRunningRoundOnlyInRound(SessionState state, List<SessionRound> rounds) {
        if (state != SessionState.IN_ROUND && rounds.stream().anyMatch(SessionRound::isRunning)) {
            throw new IllegalArgumentException("A round can run only while the session is IN_ROUND");
        }
    }
}
