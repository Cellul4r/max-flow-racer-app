package io.github.cellul4r.max_flow_racer.livesession.application.support;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.EndGameGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.EndedGame;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.EndRoundGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.RoundControlResult;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.RoundPlace;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.RoundPlaceGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.RoundTimerGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;

/**
 * Ends rounds of the games in an {@link InMemoryGameSessionRepository} with
 * the same {@link GameSession} rules as the JPA adapter. Attempts are not
 * kept here: a test says which rounds everyone has finished. Closing the
 * attempts, the locks, and the round door are covered by the JPA adapter tests.
 */
public final class InMemoryRoundEndings implements EndRoundGateway, EndGameGateway, RoundTimerGateway,
        RoundPlaceGateway {
    private final InMemoryGameSessionRepository sessions;
    private final Map<Long, RoundPlace> roundsById = new HashMap<>();
    private final Set<Long> finishedByEveryone = new HashSet<>();
    private final Set<RoundPlace> failing = new HashSet<>();

    public InMemoryRoundEndings(InMemoryGameSessionRepository sessions) {
        this.sessions = sessions;
    }

    /** Gives a round the database ID gameplay would know it by. */
    public void identify(long roundId, long sessionId, int roundNumber) {
        roundsById.put(roundId, new RoundPlace(sessionId, roundNumber));
    }

    /** Every active player of the round has a verified finish. */
    public void everyoneFinished(long roundId) {
        finishedByEveryone.add(roundId);
    }

    /** Ending this round fails, standing in for a database error. */
    public void failToEnd(long sessionId, int roundNumber) {
        failing.add(new RoundPlace(sessionId, roundNumber));
    }

    @Override
    public Optional<RoundPlace> findPlace(long roundId) {
        return Optional.ofNullable(roundsById.get(roundId));
    }

    @Override
    public RoundControlResult endByHost(long sessionId, long hostId, int roundNumber, Instant now) {
        Optional<GameSession> found = sessions.findByIdAndHostId(sessionId, hostId);
        if (found.isEmpty()) {
            return new RoundControlResult.NoSession();
        }
        GameSession game = found.get();
        Optional<RoundControlResult> refused = game.refusalToEnd(roundNumber).map(RoundControlResult.Refused::new);
        return refused.orElseGet(() -> new RoundControlResult.Done(end(game, roundNumber, RoundEndReason.HOST, now)));
    }

    @Override
    public Optional<EndedGame> endGameByHost(long sessionId, long hostId, Instant now) {
        return sessions.findByIdAndHostId(sessionId, hostId).map(found -> {
            Optional<Integer> running = found.runningRound().map(SessionRound::roundNumber);
            GameSession game = running.map(round -> end(found, round, RoundEndReason.HOST, now)).orElse(found);
            boolean closes = game.state() != SessionState.FINISHED;
            GameSession ended = closes ? game.closeByHost(now) : game;
            sessions.store(ended);
            return new EndedGame(ended, running.map(OptionalInt::of).orElseGet(OptionalInt::empty), closes);
        });
    }

    @Override
    public boolean endIfOverdue(long sessionId, int roundNumber, Instant now) {
        if (failing.contains(new RoundPlace(sessionId, roundNumber))) {
            throw new IllegalStateException("The database is down");
        }
        GameSession game = sessions.byId(sessionId).orElseThrow();
        if (!game.rounds().get(roundNumber - 1).isOverdueAt(now)) {
            return false;
        }
        end(game, roundNumber, RoundEndReason.TIME_UP, now);
        return true;
    }

    @Override
    public Optional<RoundPlace> endIfAllFinished(long roundId, Instant now) {
        RoundPlace round = roundsById.get(roundId);
        if (round == null || !finishedByEveryone.contains(roundId)) {
            return Optional.empty();
        }
        GameSession game = sessions.byId(round.sessionId()).orElseThrow();
        if (!game.rounds().get(round.roundNumber() - 1).isRunning()) {
            return Optional.empty();
        }
        end(game, round.roundNumber(), RoundEndReason.ALL_FINISHED, now);
        return Optional.of(round);
    }

    @Override
    public List<RoundPlace> findOverdueRounds(Instant now) {
        return sessions.saved().stream()
                .flatMap(game -> game.rounds().stream()
                        .filter(round -> round.isOverdueAt(now))
                        .map(round -> new Overdue(new RoundPlace(game.id(), round.roundNumber()),
                                round.timing().orElseThrow().deadlineAt())))
                .sorted(Comparator.comparing(Overdue::deadline))
                .map(Overdue::round)
                .toList();
    }

    @Override
    public int activateStartedRounds(Instant now) {
        int activated = 0;
        for (GameSession game : sessions.saved()) {
            List<SessionRound> rounds = game.rounds().stream().map(round -> activated(round, now)).toList();
            if (!rounds.equals(game.rounds())) {
                activated += (int) rounds.stream().filter(round -> !game.rounds().contains(round)).count();
                sessions.store(new GameSession(game.id(), game.hostId(), game.sourceConfigurationId(),
                        game.joinCode(), game.settings(), game.state(), game.launchedAt(), new RoundSchedule<>(rounds),
                        game.hostAbsence(), game.closing()));
            }
        }
        return activated;
    }

    private GameSession end(GameSession game, int roundNumber, RoundEndReason reason, Instant now) {
        GameSession ended = game.endRound(roundNumber, reason, now);
        sessions.store(ended);
        return ended;
    }

    /** The stored COUNTDOWN round as ACTIVE once its countdown is over. */
    private static SessionRound activated(SessionRound round, Instant now) {
        if (round.state() != RoundState.COUNTDOWN || round.stateAt(now) != RoundState.ACTIVE) {
            return round;
        }
        return new SessionRound(round.roundNumber(), round.problemId(), round.timeLimitMinutes(), RoundState.ACTIVE,
                round.timing(), round.ending());
    }

    private record Overdue(RoundPlace round, Instant deadline) {
    }
}
