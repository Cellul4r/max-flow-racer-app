package io.github.cellul4r.max_flow_racer.livesession.application;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.EndedRounds;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.LoadEndedRoundsGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.AttemptSummary;
import io.github.cellul4r.max_flow_racer.livesession.domain.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.SessionRound;

/**
 * Games from the in-memory sessions, with attempts the test gives per round.
 * Like the JPA adapter, only ended rounds are handed out, and a round without
 * given attempts has none.
 */
final class InMemoryEndedRounds implements LoadEndedRoundsGateway {
    private final InMemoryGameSessionRepository sessions;
    private final Map<Integer, List<AttemptSummary>> attempts = new HashMap<>();

    InMemoryEndedRounds(InMemoryGameSessionRepository sessions) {
        this.sessions = sessions;
    }

    void attempts(int roundNumber, AttemptSummary... roundAttempts) {
        attempts.put(roundNumber, List.of(roundAttempts));
    }

    @Override
    public Optional<EndedRounds> findEndedRounds(long sessionId) {
        return sessions.byId(sessionId).map(this::withAttempts);
    }

    private EndedRounds withAttempts(GameSession game) {
        return new EndedRounds(game, game.rounds().stream()
                .filter(SessionRound::isEnded)
                .collect(Collectors.toMap(SessionRound::roundNumber,
                        round -> attempts.getOrDefault(round.roundNumber(), List.of()))));
    }
}
