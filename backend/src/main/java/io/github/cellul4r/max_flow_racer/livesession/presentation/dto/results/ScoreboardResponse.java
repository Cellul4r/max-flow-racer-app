package io.github.cellul4r.max_flow_racer.livesession.presentation.dto.results;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import io.github.cellul4r.max_flow_racer.livesession.application.results.ScoreboardView;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundTiming;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A round's live board for the host (FR-081, LS-6d), in the same shapes as
 * the results pages: the round's lines best first, where RACING marks a
 * player still solving while the round runs, and the game's totals counting
 * this round's points. An ended round's board is its results.
 */
public record ScoreboardResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long sessionId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int roundNumber,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<RoundResultRowResponse> rows,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<StandingResponse> standings) {

    public static ScoreboardResponse from(ScoreboardView view) {
        Map<Long, Participant> players = RoundResultsResponse.byId(view.players());
        Instant openedAt = view.round().timing().map(RoundTiming::startedAt).orElseThrow();
        return new ScoreboardResponse(view.game().id(), view.round().roundNumber(),
                view.board().rows().stream()
                        .map(line -> RoundResultRowResponse.from(line, players.get(line.participantId()), openedAt))
                        .toList(),
                GameResultsResponse.standings(view.totals(), players, view.scoreboard().rounds()));
    }
}
