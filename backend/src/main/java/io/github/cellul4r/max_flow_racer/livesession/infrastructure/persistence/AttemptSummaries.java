package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import java.util.List;
import java.util.Map;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundAttemptsGateway;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptProgress;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.AttemptSummary;

/** Reads a round's attempts through gameplay's port as what live-session's results need. */
final class AttemptSummaries {
    private AttemptSummaries() {
    }

    static List<AttemptSummary> inRound(RoundAttemptsGateway attempts, long roundId) {
        return attempts.progressInRound(roundId).entrySet().stream()
                .map(AttemptSummaries::summaryOf)
                .toList();
    }

    private static AttemptSummary summaryOf(Map.Entry<Long, AttemptProgress> attempt) {
        AttemptProgress progress = attempt.getValue();
        return new AttemptSummary(attempt.getKey(), progress.status(), progress.incorrectFinalSubmissions(),
                progress.finishedAt());
    }
}
