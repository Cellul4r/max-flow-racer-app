package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.transaction.annotation.Transactional;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundAttemptsGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.EndedRounds;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.LoadEndedRoundsGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.AttemptSummary;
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
public class JpaGameResultsAdapter implements LoadEndedRoundsGateway {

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

    private EndedRounds withEndedRoundsAttempts(GameSessionEntity game) {
        Map<Integer, List<AttemptSummary>> attemptsByRound = game.getRounds().stream()
                .filter(round -> round.getEndedAt() != null)
                .collect(Collectors.toMap(round -> round.getRoundNumber(),
                        round -> AttemptSummaries.inRound(attempts, round.getId())));
        return new EndedRounds(GameSessionEntityMapper.toDomain(game), attemptsByRound);
    }
}
