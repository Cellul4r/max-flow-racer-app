package io.github.cellul4r.max_flow_racer.livesession.application;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.GameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.domain.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.NewGameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.SessionState;

/**
 * Sessions kept in memory with IDs 1, 2, 3, ... A join code is taken when an
 * unfinished stored session uses it, or when a test holds it to stand in for
 * another host's session. Database guarantees are covered by the JPA adapter
 * tests.
 */
final class InMemoryGameSessionRepository implements GameSessionRepository {
    private final Map<Long, GameSession> sessions = new LinkedHashMap<>();
    private final Set<JoinCode> heldCodes = new HashSet<>();
    private long nextId = 1;
    private int createCalls;

    void holdCodes(String... codes) {
        for (String code : codes) {
            heldCodes.add(new JoinCode(code));
        }
    }

    int createCalls() {
        return createCalls;
    }

    List<GameSession> saved() {
        return List.copyOf(sessions.values());
    }

    /** Moves a stored session to another state, standing in for LS-4's round controls. */
    void changeState(long id, SessionState state) {
        GameSession s = byId(id).orElseThrow();
        sessions.put(id, new GameSession(s.id(), s.hostId(), s.sourceConfigurationId(), s.joinCode(), s.settings(),
                state, s.launchedAt(), s.schedule()));
    }

    /** The unfinished stored session using the code. */
    Optional<GameSession> openByCode(JoinCode code) {
        return sessions.values().stream()
                .filter(session -> session.state() != SessionState.FINISHED && session.joinCode().equals(code))
                .findFirst();
    }

    Optional<GameSession> byId(long id) {
        return Optional.ofNullable(sessions.get(id));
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

    private boolean isTaken(JoinCode code) {
        return heldCodes.contains(code) || sessions.values().stream()
                .anyMatch(session -> session.state() != SessionState.FINISHED && session.joinCode().equals(code));
    }
}
