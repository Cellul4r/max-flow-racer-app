package io.github.cellul4r.max_flow_racer.livesession.presentation.dto.game;

import java.time.Instant;

import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEnding;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundTiming;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One frozen round of a session, as its host sees it. Named apart from the
 * configuration's {@code Round} schema, because OpenAPI schemas are named by
 * simple class name. The state is the round's real state at the response's
 * server time; the times stay {@code null} until the round starts, and the
 * end and its reason until it ends.
 */
public record SessionRoundResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int roundNumber,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long problemId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int timeLimitMinutes,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) RoundState state,
        Instant countdownStartedAt,
        Instant startedAt,
        Instant deadlineAt,
        Instant endedAt,
        RoundEndReason endReason) {

    public static SessionRoundResponse from(SessionRound round, Instant serverTime) {
        var timing = round.timing();
        var ending = round.ending();
        return new SessionRoundResponse(round.roundNumber(), round.problemId(), round.timeLimitMinutes(),
                round.stateAt(serverTime),
                timing.map(RoundTiming::countdownStartedAt).orElse(null),
                timing.map(RoundTiming::startedAt).orElse(null),
                timing.map(RoundTiming::deadlineAt).orElse(null),
                ending.map(RoundEnding::endedAt).orElse(null),
                ending.map(RoundEnding::reason).orElse(null));
    }
}
