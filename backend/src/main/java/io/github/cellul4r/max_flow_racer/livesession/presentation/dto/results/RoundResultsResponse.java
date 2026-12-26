package io.github.cellul4r.max_flow_racer.livesession.presentation.dto.results;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import io.github.cellul4r.max_flow_racer.livesession.application.results.RoundResultsView;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEnding;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundTiming;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * An ended round's results, the same for the host and every player (FR-046):
 * every player of the game, best first. {@code myPlayerId} marks the
 * player's own line and is {@code null} on the host's view.
 */
public record RoundResultsResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long sessionId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int roundNumber,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int timeLimitMinutes,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) RoundEndReason endReason,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant endedAt,
        Long myPlayerId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<RoundResultRowResponse> rows) {

    public static RoundResultsResponse from(RoundResultsView view) {
        RoundEnding ending = view.round().ending().orElseThrow();
        Instant openedAt = view.round().timing().map(RoundTiming::startedAt).orElseThrow();
        Map<Long, Participant> players = byId(view.players());
        return new RoundResultsResponse(view.game().id(), view.round().roundNumber(),
                view.round().timeLimitMinutes(), ending.reason(), ending.endedAt(), view.me().orElse(null),
                view.results().rows().stream()
                        .map(line -> RoundResultRowResponse.from(line, players.get(line.participantId()), openedAt))
                        .toList());
    }

    static Map<Long, Participant> byId(List<Participant> players) {
        return players.stream().collect(Collectors.toMap(Participant::id, Function.identity()));
    }
}
