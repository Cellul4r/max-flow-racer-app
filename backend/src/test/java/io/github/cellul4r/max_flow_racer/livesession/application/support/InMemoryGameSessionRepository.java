package io.github.cellul4r.max_flow_racer.livesession.application.support;

import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongToIntFunction;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.game.GameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.AwayHost;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.RoundControlResult;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameClosing;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.HostAbsence;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.NewGameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;

/**
 * Sessions kept in memory with IDs 1, 2, 3, ... A join code is taken when an
 * unfinished stored session uses it, or when a test holds it to stand in for
 * another host's session. Starting a round asks the same {@link GameSession}
 * rules as the JPA adapter, counting players through the
 * {@link InMemoryParticipantRepository} built on this one (none without it).
 * Database guarantees, such as the lock, are covered by the JPA adapter tests.
 */
public final class InMemoryGameSessionRepository implements GameSessionRepository {
    private final Map<Long, GameSession> sessions = new LinkedHashMap<>();
    private final Set<JoinCode> heldCodes = new HashSet<>();
    private final Set<Long> failingToClose = new HashSet<>();
    private long nextId = 1;
    private int createCalls;
    private LongToIntFunction activePlayers = sessionId -> 0;

    /** Called by the participant fake, so starting a round counts its active players. */
    public void countPlayersWith(LongToIntFunction counter) {
        activePlayers = counter;
    }

    public void holdCodes(String... codes) {
        for (String code : codes) {
            heldCodes.add(new JoinCode(code));
        }
    }

    public int createCalls() {
        return createCalls;
    }

    public List<GameSession> saved() {
        return List.copyOf(sessions.values());
    }

    /**
     * Moves a stored session to another state, standing in for LS-4's round
     * controls. A game moved to FINISHED without playing its rounds is one
     * whose host left at launch and never came back (LS-7), the only way a
     * game finishes with rounds it never started.
     */
    public void changeState(long id, SessionState state) {
        GameSession s = byId(id).orElseThrow();
        boolean unplayedRounds = s.rounds().stream().anyMatch(round -> !round.isStarted());
        if (state == SessionState.FINISHED && unplayedRounds) {
            HostAbsence absence = HostAbsence.since(s.launchedAt());
            sessions.put(id, new GameSession(s.id(), s.hostId(), s.sourceConfigurationId(), s.joinCode(),
                    s.settings(), state, s.launchedAt(), s.schedule(), absence,
                    absence.closesAt().map(at -> new GameClosing(at, GameEndReason.HOST_LEFT))));
            return;
        }
        sessions.put(id, new GameSession(s.id(), s.hostId(), s.sourceConfigurationId(), s.joinCode(), s.settings(),
                state, s.launchedAt(), s.schedule(), s.hostAbsence(), s.closing()));
    }

    /** The unfinished stored session using the code. */
    public Optional<GameSession> openByCode(JoinCode code) {
        return sessions.values().stream()
                .filter(session -> session.state() != SessionState.FINISHED && session.joinCode().equals(code))
                .findFirst();
    }

    public Optional<GameSession> byId(long id) {
        return Optional.ofNullable(sessions.get(id));
    }

    /** Replaces a stored session, as the round-ending fake does after the domain has changed it. */
    public void store(GameSession session) {
        if (!sessions.containsKey(session.id())) {
            throw new IllegalArgumentException("Session " + session.id() + " is not stored");
        }
        sessions.put(session.id(), session);
    }

    @Override
    public Optional<GameSession> createIfJoinCodeFree(NewGameSession session) {
        createCalls++;
        if (isTaken(session.joinCode())) {
            return Optional.empty();
        }
        GameSession saved = session.withId(nextId++);
        sessions.put(saved.id(), saved);
        return Optional.of(saved);
    }

    @Override
    public Optional<GameSession> findByIdAndHostId(long id, long hostId) {
        return Optional.ofNullable(sessions.get(id)).filter(session -> session.hostId() == hostId);
    }

    @Override
    public RoundControlResult startRound(long sessionId, long hostId, int roundNumber, Instant now) {
        Optional<GameSession> found = findByIdAndHostId(sessionId, hostId);
        if (found.isEmpty()) {
            return new RoundControlResult.NoSession();
        }
        GameSession game = found.get();
        int players = activePlayers.applyAsInt(sessionId);
        Optional<RoundControlResult> refused = game.refusalToStart(roundNumber, players)
                .map(RoundControlResult.Refused::new);
        if (refused.isPresent()) {
            return refused.get();
        }
        GameSession started = game.startRound(roundNumber, players, now);
        sessions.put(sessionId, started);
        return new RoundControlResult.Done(started);
    }

    @Override
    public RoundControlResult skipCountdown(long sessionId, long hostId, int roundNumber, Instant now) {
        Optional<GameSession> found = findByIdAndHostId(sessionId, hostId);
        if (found.isEmpty()) {
            return new RoundControlResult.NoSession();
        }
        Optional<RoundControlResult> refused = found.get().refusalToSkipCountdown(roundNumber)
                .map(RoundControlResult.Refused::new);
        if (refused.isPresent()) {
            return refused.get();
        }
        GameSession skipped = found.get().skipCountdown(roundNumber, now);
        sessions.put(sessionId, skipped);
        return new RoundControlResult.Done(skipped);
    }

    @Override
    public void hostLeft(long sessionId, long hostId, Instant now) {
        findByIdAndHostId(sessionId, hostId).ifPresent(game -> sessions.put(sessionId, game.hostLeft(now)));
    }

    @Override
    public Optional<HostAbsence> hostReturned(long sessionId, long hostId) {
        Optional<GameSession> found = findByIdAndHostId(sessionId, hostId)
                .filter(game -> !game.hostReturned().hostAbsence().equals(game.hostAbsence()));
        found.ifPresent(game -> sessions.put(sessionId, game.hostReturned()));
        return found.map(GameSession::hostAbsence);
    }

    @Override
    public int markHostsAwayAt(Instant now) {
        List<GameSession> marked = sessions.values().stream()
                .filter(game -> game.state() != SessionState.FINISHED && game.hostAbsence().since().isEmpty())
                .map(game -> game.hostLeft(now))
                .toList();
        marked.forEach(game -> sessions.put(game.id(), game));
        return marked.size();
    }

    /** Closing this game fails, standing in for a database error. */
    public void failToClose(long gameId) {
        failingToClose.add(gameId);
    }

    public void closingWorksAgain() {
        failingToClose.clear();
    }

    @Override
    public List<AwayHost> findHostsAwaySince(Instant latest) {
        return sessions.values().stream()
                .filter(game -> game.state() != SessionState.FINISHED)
                .flatMap(game -> game.hostAbsence().since().stream().map(since -> new AwayHost(game.id(), since)))
                .filter(host -> !host.since().isAfter(latest))
                .toList();
    }

    @Override
    public boolean isStillAway(AwayHost host) {
        return byId(host.gameId())
                .filter(game -> game.state() != SessionState.FINISHED)
                .filter(game -> game.hostAbsence().equals(host.absence()))
                .isPresent();
    }

    @Override
    public boolean closeIfDue(long gameId, Instant now) {
        if (failingToClose.contains(gameId)) {
            throw new IllegalStateException("The database is down");
        }
        Optional<GameSession> due = byId(gameId).filter(game -> game.isDueToCloseAt(now));
        due.ifPresent(game -> sessions.put(gameId, game.closeForAbsentHost(now)));
        return due.isPresent();
    }

    @Override
    public List<Long> findGamesIdleSince(Instant latest) {
        return sessions.values().stream()
                .filter(game -> game.isOpenTooLongAt(latest.plus(GameSession.IDLE_LIMIT)))
                .map(GameSession::id)
                .toList();
    }

    @Override
    public boolean closeIfOpenTooLong(long gameId, Instant now) {
        if (failingToClose.contains(gameId)) {
            throw new IllegalStateException("The database is down");
        }
        Optional<GameSession> due = byId(gameId).filter(game -> game.isOpenTooLongAt(now));
        due.ifPresent(game -> sessions.put(gameId, game.closeAfterTooLong(now)));
        return due.isPresent();
    }

    private boolean isTaken(JoinCode code) {
        return heldCodes.contains(code) || sessions.values().stream()
                .anyMatch(session -> session.state() != SessionState.FINISHED && session.joinCode().equals(code));
    }

    @Override
    public boolean anyUnfinished(Set<Long> sessionIds) {
        return sessionIds.stream().map(sessions::get).anyMatch(game -> game.state() != SessionState.FINISHED);
    }
}
