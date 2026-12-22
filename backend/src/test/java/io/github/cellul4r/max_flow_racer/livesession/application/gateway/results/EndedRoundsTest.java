package io.github.cellul4r.max_flow_racer.livesession.application.gateway.results;

import static io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.WHISTLE;
import static io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.session;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.AttemptSummary;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.PlayerRoundResult;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundResults;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;

/** A game's ended rounds carry attempts for exactly those rounds, and work out their results. */
class EndedRoundsTest {
    private static final GameSession ROUND_ONE_ENDED = session(9, OptionalLong.empty())
            .startRound(1, 1, WHISTLE)
            .endRound(1, RoundEndReason.HOST, WHISTLE.plusSeconds(65));
    private static final AttemptSummary ALEX_FINISHED = new AttemptSummary(3, AttemptStatus.VERIFIED_FINISHED, 0,
            Optional.of(WHISTLE.plusSeconds(35)));

    @Test
    void worksOutEachEndedRoundsResultsInRoundOrder() {
        EndedRounds filed = new EndedRounds(ROUND_ONE_ENDED, Map.of(1, List.of(ALEX_FINISHED)));

        List<RoundResults> all = filed.allResults(List.of(3L, 4L));

        assertEquals(1, all.size());
        assertEquals(List.of(3L, 4L), all.get(0).rows().stream().map(PlayerRoundResult::participantId).toList());
        assertEquals(List.of(AttemptStatus.VERIFIED_FINISHED, AttemptStatus.ENDED_BY_HOST),
                all.get(0).rows().stream().map(PlayerRoundResult::status).toList());
        assertThrows(IllegalArgumentException.class,
                () -> filed.resultsOf(ROUND_ONE_ENDED.rounds().get(1), List.of(3L)));
    }

    @Test
    void attemptsMustBeGivenForExactlyTheEndedRounds() {
        assertThrows(IllegalArgumentException.class, () -> new EndedRounds(ROUND_ONE_ENDED, Map.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new EndedRounds(ROUND_ONE_ENDED, Map.of(1, List.of(), 2, List.of())));
        assertThrows(IllegalArgumentException.class,
                () -> new EndedRounds(session(9, OptionalLong.empty()), Map.of(1, List.of())));
    }

    @Test
    void missingValuesAreRejected() {
        Map<Integer, List<AttemptSummary>> withNullList = new HashMap<>();
        withNullList.put(1, null);
        List<AttemptSummary> withNullAttempt = new ArrayList<>();
        withNullAttempt.add(null);

        assertThrows(IllegalArgumentException.class, () -> new EndedRounds(null, Map.of()));
        assertThrows(IllegalArgumentException.class, () -> new EndedRounds(ROUND_ONE_ENDED, null));
        assertThrows(IllegalArgumentException.class, () -> new EndedRounds(ROUND_ONE_ENDED, withNullList));
        assertThrows(IllegalArgumentException.class,
                () -> new EndedRounds(ROUND_ONE_ENDED, Map.of(1, withNullAttempt)));
    }

    @Test
    void theAttemptsCannotBeChangedAfterwards() {
        List<AttemptSummary> attempts = new ArrayList<>(List.of(ALEX_FINISHED));
        EndedRounds filed = new EndedRounds(ROUND_ONE_ENDED, new HashMap<>(Map.of(1, attempts)));
        attempts.clear();

        assertEquals(List.of(ALEX_FINISHED), filed.attemptsByRound().get(1));
        assertThrows(UnsupportedOperationException.class, () -> filed.attemptsByRound().put(2, List.of()));
    }
}
