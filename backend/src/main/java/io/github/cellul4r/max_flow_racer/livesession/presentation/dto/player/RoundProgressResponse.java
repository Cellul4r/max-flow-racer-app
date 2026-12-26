package io.github.cellul4r.max_flow_racer.livesession.presentation.dto.player;

import java.time.Instant;

import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEnding;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundTiming;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One round of the game, as a player sees it: like the host's
 * {@code SessionRoundResponse} but without the problem, because racers must
 * not see future graphs (FR-027). The state is the round's real state at the
 * response's server time; the times stay {@code null} until they happen.
 */
public record RoundProgressResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int roundNumber,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int timeLimitMinutes,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) RoundState state,
        Instant countdownStartedAt,
        Instant startedAt,
        Instant deadlineAt,
        Instant endedAt,
        RoundEndReason endReason) {

    public static RoundProgressResponse from(SessionRound round, Instant serverTime) {
        var timing = round.timing();
        var ending = round.ending();
        return new RoundProgressResponse(round.roundNumber(), round.timeLimitMinutes(), round.stateAt(serverTime),
                timing.map(RoundTiming::countdownStartedAt).orElse(null),
                timing.map(RoundTiming::startedAt).orElse(null),
                timing.map(RoundTiming::deadlineAt).orElse(null),
                ending.map(RoundEnding::endedAt).orElse(null),
                ending.map(RoundEnding::reason).orElse(null));
    }
}
