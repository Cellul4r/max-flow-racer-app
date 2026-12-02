package io.github.cellul4r.max_flow_racer.gameplay.application;

import java.time.Clock;
import java.time.Instant;
import java.util.function.BiFunction;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.ActiveRoundGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.LoadPlayerAttemptGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.SavePlayerAttemptGateway;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptResult;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.StaleAttemptException;

/**
 * The steps every player action shares, so each use case supplies only its own
 * action: find the participant's attempt, check that its round is still open
 * at the server time, apply the action, and save the attempt only if the
 * action changed it. The save is conditional on the revision the attempt was
 * loaded at, so a request that lost a race is rejected instead of overwriting
 * the winner (FR-111, NFR-016). A retried action gets its earlier reply from
 * the attempt without a second save (NFR-012).
 */
public final class AttemptActionRunner {
    private final LoadPlayerAttemptGateway loadGateway;
    private final SavePlayerAttemptGateway saveGateway;
    private final ActiveRoundGateway rounds;
    private final Clock clock;

    public AttemptActionRunner(LoadPlayerAttemptGateway loadGateway, SavePlayerAttemptGateway saveGateway,
            ActiveRoundGateway rounds, Clock clock) {
        if (loadGateway == null || saveGateway == null || rounds == null || clock == null) {
            throw new IllegalArgumentException("Attempt action dependencies must not be null");
        }
        this.loadGateway = loadGateway;
        this.saveGateway = saveGateway;
        this.rounds = rounds;
        this.clock = clock;
    }

    /**
     * Runs {@code action} on the participant's attempt. The action receives the
     * attempt and the server time, and calls one of the attempt's methods,
     * whose own guards and rules decide what changes.
     */
    public <R extends AttemptResult> R run(long participantId, long attemptId,
            BiFunction<PlayerAttempt, Instant, R> action) {
        if (action == null) {
            throw new IllegalArgumentException("Action must not be null");
        }
        requirePositive(participantId, "Participant ID");
        requirePositive(attemptId, "Attempt ID");
        PlayerAttempt attempt = loadGateway.findByIdAndParticipantId(attemptId, participantId)
                .orElseThrow(AttemptNotFoundException::new);
        Instant now = clock.instant();
        if (!rounds.isOpen(attemptId, now)) {
            throw new RoundClosedException();
        }
        long loadedRevision = attempt.revision();
        R reply = action.apply(attempt, now);
        if (attempt.revision() != loadedRevision
                && !saveGateway.saveIfRevisionMatches(attemptId, loadedRevision, attempt)) {
            throw new StaleAttemptException();
        }
        return reply;
    }

    private static void requirePositive(long id, String name) {
        if (id <= 0) {
            throw new InvalidAttemptRequestException(name + " must be positive");
        }
    }
}
