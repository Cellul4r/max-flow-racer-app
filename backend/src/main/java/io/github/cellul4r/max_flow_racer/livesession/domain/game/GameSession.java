package io.github.cellul4r.max_flow_racer.livesession.domain.game;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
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
 * ({@link #closeForAbsentHost}, FR-106 to FR-109).
 *
 * <p>A game also closes when its host ends it ({@link #closeByHost}, FR-101),
 * or when no round has started for {@link #IDLE_LIMIT}
 * ({@link #closeAfterTooLong}), so a forgotten game gives its join code back.
 * However it closes, it is FINISHED with a {@link GameClosing} and keeps the
 * rounds it played, and only a closed game has rounds it never started.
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
        Optional<GameClosing> closing) {

    /**
     * How long a game stays open without a round starting (owner, 2026-12-23).
     * Shorter than the players' 12-hour seat cookie, so nobody loses their
     * seat while they wait.
     */
    public static final Duration IDLE_LIMIT = Duration.ofHours(8);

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
        if (hostAbsence == null || closing == null) {
            throw new IllegalArgumentException("Host absence and closing must not be null");
        }
        requireRoundsStartInOrder(schedule.rounds());
        requireRunningRoundOnlyInRound(state, schedule.rounds());
        requireClosingOnlyForUnplayedRounds(state, schedule.rounds(), closing, launchedAt);
    }

    /** A game whose host is present and that has not been closed. */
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
     * (FR-047), or when it closed. Derived from the rounds otherwise, so the
     * two can never disagree.
     */
    public Optional<Instant> endedAt() {
        if (state != SessionState.FINISHED) {
            return Optional.empty();
        }
        if (closing.isPresent()) {
            return closing.map(GameClosing::at);
        }
        return rounds().getLast().ending().map(RoundEnding::endedAt);
    }

    /** Why the game finished; empty until it has. */
    public Optional<GameEndReason> endReason() {
        if (state != SessionState.FINISHED) {
            return Optional.empty();
        }
        return Optional.of(closing.map(GameClosing::reason).orElse(GameEndReason.COMPLETED));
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
        return closed(now, GameEndReason.HOST_LEFT);
    }

    /**
     * When the game closes if no round starts: {@link #IDLE_LIMIT} after its
     * last round ended, or after the launch while none has. Empty while a
     * round is running, which is never cut short, and once FINISHED.
     */
    public Optional<Instant> openUntil() {
        if (state == SessionState.FINISHED || runningRound().isPresent()) {
            return Optional.empty();
        }
        return Optional.of(idleSince().plus(IDLE_LIMIT));
    }

    /** True once no round has started for {@link #IDLE_LIMIT}, whether the host is there or not. */
    public boolean isOpenTooLongAt(Instant now) {
        if (now == null) {
            throw new IllegalArgumentException("Time must not be null");
        }
        return openUntil().filter(until -> !now.isBefore(until)).isPresent();
    }

    /** Closes a game nobody has played for too long: FINISHED now, keeping the rounds played. */
    public GameSession closeAfterTooLong(Instant now) {
        if (!isOpenTooLongAt(now)) {
            throw new IllegalStateException("This game has not been open for too long");
        }
        return closed(now, GameEndReason.OPEN_TOO_LONG);
    }

    /**
     * The host ends the game before its last round (FR-101): FINISHED now,
     * keeping the rounds played. A running round has to end first
     * ({@link #endRound}), so its players are scored.
     */
    public GameSession closeByHost(Instant now) {
        if (now == null) {
            throw new IllegalArgumentException("Time must not be null");
        }
        if (state == SessionState.FINISHED || runningRound().isPresent()) {
            throw new IllegalStateException("Only an unfinished game without a running round can be ended");
        }
        return closed(now, GameEndReason.ENDED_BY_HOST);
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

    /** Why this round's countdown cannot be skipped now; empty while the round is running, as for its end. */
    public Optional<RoundControlRefusal> refusalToSkipCountdown(int roundNumber) {
        return refusalToEnd(roundNumber);
    }

    /** Starts the running round now instead of at the end of its countdown (see {@link SessionRound#skipCountdown}). */
    public GameSession skipCountdown(int roundNumber, Instant now) {
        refuseIfAny(refusalToSkipCountdown(roundNumber));
        return with(replaced(findRound(roundNumber).orElseThrow().skipCountdown(now)), state);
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

    /** Since when nothing has been played: the end of the last round, or the launch. */
    private Instant idleSince() {
        return rounds().stream()
                .flatMap(round -> round.ending().stream())
                .map(RoundEnding::endedAt)
                .max(Comparator.naturalOrder())
                .orElse(launchedAt);
    }

    private GameSession closed(Instant now, GameEndReason reason) {
        return new GameSession(id, hostId, sourceConfigurationId, joinCode, settings, SessionState.FINISHED,
                launchedAt, schedule, hostAbsence, Optional.of(new GameClosing(now, reason)));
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
                new RoundSchedule<>(rounds), hostAbsence, closing);
    }

    private GameSession withHostAbsence(HostAbsence newAbsence) {
        return new GameSession(id, hostId, sourceConfigurationId, joinCode, settings, state, launchedAt, schedule,
                newAbsence, closing);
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

    /** Only a closed game is FINISHED with rounds it never started, and only such a game has a closing. */
    private static void requireClosingOnlyForUnplayedRounds(SessionState state, List<SessionRound> rounds,
            Optional<GameClosing> closing, Instant launchedAt) {
        boolean unplayedRounds = rounds.stream().anyMatch(round -> !round.isStarted());
        boolean closable = state == SessionState.FINISHED && unplayedRounds;
        if (closing.isPresent() != closable) {
            throw new IllegalArgumentException("Only a finished game with rounds it never started was closed");
        }
        if (closing.isPresent() && closing.get().at().isBefore(launchedAt)) {
            throw new IllegalArgumentException("A game cannot close before it was launched");
        }
    }

    private static void requireRunningRoundOnlyInRound(SessionState state, List<SessionRound> rounds) {
        if (state != SessionState.IN_ROUND && rounds.stream().anyMatch(SessionRound::isRunning)) {
            throw new IllegalArgumentException("A round can run only while the session is IN_ROUND");
        }
    }
}
