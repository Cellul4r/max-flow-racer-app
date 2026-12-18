package io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.AttemptClosing;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundAttemptsGateway;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptProgress;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.entity.PlayerAttemptEntity;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.repository.PlayerAttemptJpaRepository;

/**
 * Reads and closes a round's attempts for the end-round transaction of the
 * live-session module. Both methods need that transaction: the caller has
 * shut the round door first, so the attempts read here are the ones that get
 * closed, and the closing commits with the round's end or not at all.
 *
 * <p>Not component-scanned: {@code GameplayConfiguration} registers it as the
 * single {@code RoundAttemptsGateway} bean, like every adapter in this
 * project.
 */
public class JpaRoundAttemptsAdapter implements RoundAttemptsGateway {

    private final PlayerAttemptJpaRepository attempts;

    public JpaRoundAttemptsAdapter(PlayerAttemptJpaRepository attempts) {
        if (attempts == null) {
            throw new IllegalArgumentException("Attempt repository must not be null");
        }
        this.attempts = attempts;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Map<Long, AttemptProgress> progressInRound(long roundId) {
        return attempts.findByRoundId(roundId).stream()
                .collect(Collectors.toUnmodifiableMap(PlayerAttemptEntity::getParticipantId,
                        JpaRoundAttemptsAdapter::progressOf));
    }

    /** One UPDATE for every listed attempt; nothing at all when the list is empty. */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void close(long roundId, List<AttemptClosing> closings, Instant now) {
        requireValid(closings, now);
        if (closings.isEmpty()) {
            return;
        }
        int closed = attempts.closeInRound(roundId,
                closings.stream().map(AttemptClosing::participantId).toArray(Long[]::new),
                closings.stream().map(closing -> closing.status().name()).toArray(String[]::new),
                closings.stream().map(AttemptClosing::points).toArray(Integer[]::new),
                now);
        if (closed != closings.size()) {
            throw new IllegalStateException("Round " + roundId + " closed " + closed + " of " + closings.size()
                    + " attempts: some are missing or were closed another way");
        }
    }

    private static AttemptProgress progressOf(PlayerAttemptEntity attempt) {
        return new AttemptProgress(attempt.getAttemptRevision(), attempt.getStatus(),
                attempt.getIncorrectFinalSubmissions(), Optional.ofNullable(attempt.getVerifiedFinishedAt()));
    }

    private static void requireValid(List<AttemptClosing> closings, Instant now) {
        if (closings == null || now == null || closings.stream().anyMatch(closing -> closing == null)) {
            throw new IllegalArgumentException("Closings and time must not be null");
        }
        long players = closings.stream().map(AttemptClosing::participantId).collect(Collectors.toCollection(
                HashSet::new)).size();
        if (players != closings.size()) {
            throw new IllegalArgumentException("Each attempt may be closed only once");
        }
    }
}
