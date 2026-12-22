package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.transaction.annotation.Transactional;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundAttemptsGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.results.EndedRounds;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.results.LoadEndedRoundsGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.results.LoadScoreboardGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.results.ScoreboardSource;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.AttemptSummary;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.GameSessionEntity;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.GameSessionJpaRepository;

/**
 * Reads a game and the attempts of its ended rounds for the results pages
 * (LS-4g), without locks. A round's attempts are read only once it has ended,
 * and ending it closed them in the same commit (see
 * {@link JpaRoundEndingAdapter}), so they never change afterwards and the
 * reads cannot catch a round half ended.
 *
 * <p>Not component-scanned: {@code LiveSessionConfiguration} registers it.
 */
public class JpaGameResultsAdapter implements LoadEndedRoundsGateway, LoadScoreboardGateway {

    private final GameSessionJpaRepository sessions;
    private final RoundAttemptsGateway attempts;

    public JpaGameResultsAdapter(GameSessionJpaRepository sessions, RoundAttemptsGateway attempts) {
        if (sessions == null || attempts == null) {
            throw new IllegalArgumentException("Game results dependencies must not be null");
        }
        this.sessions = sessions;
        this.attempts = attempts;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<EndedRounds> findEndedRounds(long sessionId) {
        return sessions.findWithRoundsById(sessionId).map(this::withEndedRoundsAttempts);
    }

    /**
     * The ended rounds for the totals, and the asked round's attempts even
     * while it runs (LS-6d); none for a round not started or not in the game.
     */
    @Override
    @Transactional(readOnly = true)
    public Optional<ScoreboardSource> findScoreboard(long sessionId, int roundNumber) {
        return sessions.findWithRoundsById(sessionId).map(game -> new ScoreboardSource(withEndedRoundsAttempts(game),
                game.getRounds().stream()
                        .filter(round -> round.getRoundNumber() == roundNumber && round.getStartedAt() != null)
                        .findFirst()
                        .map(round -> AttemptSummaries.inRound(attempts, round.getId()))
                        .orElse(List.of())));
    }

    private EndedRounds withEndedRoundsAttempts(GameSessionEntity game) {
        Map<Integer, List<AttemptSummary>> attemptsByRound = game.getRounds().stream()
                .filter(round -> round.getEndedAt() != null)
                .collect(Collectors.toMap(round -> round.getRoundNumber(),
                        round -> AttemptSummaries.inRound(attempts, round.getId())));
        return new EndedRounds(GameSessionEntityMapper.toDomain(game), attemptsByRound);
    }
}
