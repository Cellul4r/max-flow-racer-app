package io.github.cellul4r.max_flow_racer.livesession.application;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.EndedRounds;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.LoadEndedRoundsGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.LoadScoreboardGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.ScoreboardSource;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.AttemptSummary;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;

/**
 * Games from the in-memory sessions, with attempts the test gives per round.
 * Like the JPA adapter, only ended rounds are handed out, and a round without
 * given attempts has none.
 */
final class InMemoryEndedRounds implements LoadEndedRoundsGateway, LoadScoreboardGateway {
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

    /** The round's stored attempts, even while it runs; none for a round that has none. */
    @Override
    public Optional<ScoreboardSource> findScoreboard(long sessionId, int roundNumber) {
        return findEndedRounds(sessionId)
                .map(filed -> new ScoreboardSource(filed, attempts.getOrDefault(roundNumber, List.of())));
    }

    private EndedRounds withAttempts(GameSession game) {
        return new EndedRounds(game, game.rounds().stream()
                .filter(SessionRound::isEnded)
                .collect(Collectors.toMap(SessionRound::roundNumber,
                        round -> attempts.getOrDefault(round.roundNumber(), List.of()))));
    }
}
