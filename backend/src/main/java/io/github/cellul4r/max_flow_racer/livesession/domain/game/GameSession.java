package io.github.cellul4r.max_flow_racer.livesession.domain.game;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundControlRefusal;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEnding;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;

/**
 * A saved live session with its frozen settings and rounds (FR-018). The
 * source configuration is empty once that configuration has been deleted;
 * the session and its problems stay. The checks guard technical integrity.
 *
 * <p>The host runs the rounds one at a time and in order: LOBBY -> IN_ROUND
 * <-> BETWEEN_ROUNDS -> FINISHED. Like {@code Lobby}, the rules answer with a
 * {@link RoundControlRefusal} first ({@link #refusalToStart},
 * {@link #refusalToEnd}), so the caller can turn it into a message before it
 * calls {@link #startRound} or {@link #endRound}.
 *
 * <p>A host who goes away leaves the game running (FR-104): the
 * {@link HostAbsence} only records since when. Once its grace and suspension
 * have passed and no round is running, the game closes gracefully
 * ({@link #closeForAbsentHost}): it is FINISHED at {@code closedAt} with end
 * reason {@link GameEndReason#HOST_LEFT} and keeps the rounds it played
 * (FR-106 to FR-109). Only a closed game finishes with rounds it never
 * started, which is how the end reason is told apart without storing it.
 */
public record GameSession(
        long id,
        long hostId,
        OptionalLong sourceConfigurationId,
        JoinCode joinCode,
        GameSettings settings,
        SessionState state,
        Instant launchedAt,
        RoundSchedule<SessionRound> schedule,
        HostAbsence hostAbsence,
        Optional<Instant> closedAt) {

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
        if (hostAbsence == null || closedAt == null) {
            throw new IllegalArgumentException("Host absence and closing time must not be null");
        }
        requireRoundsStartInOrder(schedule.rounds());
        requireRunningRoundOnlyInRound(state, schedule.rounds());
        requireClosingOnlyForUnplayedRounds(state, schedule.rounds(), closedAt, launchedAt);
    }

    /** A game whose host is present and that has not been closed for an absent host. */
    public GameSession(long id, long hostId, OptionalLong sourceConfigurationId, JoinCode joinCode,
            GameSettings settings, SessionState state, Instant launchedAt, RoundSchedule<SessionRound> schedule) {
        this(id, hostId, sourceConfigurationId, joinCode, settings, state, launchedAt, schedule, HostAbsence.none(),
                Optional.empty());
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
     * (FR-047), or when it closed for an absent host. Derived from the
     * rounds otherwise, so the two can never disagree.
     */
    public Optional<Instant> endedAt() {
        if (state != SessionState.FINISHED) {
            return Optional.empty();
        }
        if (closedAt.isPresent()) {
            return closedAt;
        }
        return rounds().getLast().ending().map(RoundEnding::endedAt);
    }

    /** Why the game finished; empty until it has. */
    public Optional<GameEndReason> endReason() {
        if (state != SessionState.FINISHED) {
            return Optional.empty();
        }
        return Optional.of(closedAt.isPresent() ? GameEndReason.HOST_LEFT : GameEndReason.COMPLETED);
    }

    /**
     * The host's last connection closed at this time. Leaving again keeps the
     * first time, and a finished game no longer waits for its host. Rounds
     * keep running either way (FR-104).
     */
    public GameSession hostLeft(Instant now) {
        if (now == null) {
            throw new IllegalArgumentException("Time must not be null");
        }
        if (state == SessionState.FINISHED || hostAbsence.since().isPresent()) {
            return this;
        }
        return withHostAbsence(HostAbsence.since(now));
    }

    /**
     * The host is connected again and has their presenter controls back
     * (FR-105). A finished game keeps its absence: a closed game was closed
     * for it.
     */
    public GameSession hostReturned() {
        if (state == SessionState.FINISHED || hostAbsence.since().isEmpty()) {
            return this;
        }
        return withHostAbsence(HostAbsence.none());
    }

    /**
     * True once the host's grace and suspension have passed and no round is
     * running: a running round always ends on its own first, never cut short
     * by the closing (owner, 2026-12-22).
     */
    public boolean isDueToCloseAt(Instant now) {
        return state != SessionState.FINISHED
                && hostAbsence.stateAt(now) == HostAbsenceState.CLOSE_DUE
                && runningRound().isEmpty();
    }

    /** Closes the game for its absent host: FINISHED now, keeping the rounds played (FR-106, FR-108). */
    public GameSession closeForAbsentHost(Instant now) {
        if (!isDueToCloseAt(now)) {
            throw new IllegalStateException("This game is not due to close");
        }
        return new GameSession(id, hostId, sourceConfigurationId, joinCode, settings, SessionState.FINISHED,
                launchedAt, schedule, hostAbsence, Optional.of(now));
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
                new RoundSchedule<>(rounds), hostAbsence, closedAt);
    }

    private GameSession withHostAbsence(HostAbsence newAbsence) {
        return new GameSession(id, hostId, sourceConfigurationId, joinCode, settings, state, launchedAt, schedule,
                newAbsence, closedAt);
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

    /**
     * Only a game closed for its absent host is FINISHED with rounds it never
     * started, and only such a game has a closing time.
     */
    private static void requireClosingOnlyForUnplayedRounds(SessionState state, List<SessionRound> rounds,
            Optional<Instant> closedAt, Instant launchedAt) {
        boolean unplayedRounds = rounds.stream().anyMatch(round -> !round.isStarted());
        boolean closable = state == SessionState.FINISHED && unplayedRounds;
        if (closedAt.isPresent() != closable) {
            throw new IllegalArgumentException(
                    "Only a finished game with rounds it never started was closed for its host");
        }
        if (closedAt.isPresent() && closedAt.get().isBefore(launchedAt)) {
            throw new IllegalArgumentException("A game cannot close before it was launched");
        }
    }

    private static void requireRunningRoundOnlyInRound(SessionState state, List<SessionRound> rounds) {
        if (state != SessionState.IN_ROUND && rounds.stream().anyMatch(SessionRound::isRunning)) {
            throw new IllegalArgumentException("A round can run only while the session is IN_ROUND");
        }
    }
}
