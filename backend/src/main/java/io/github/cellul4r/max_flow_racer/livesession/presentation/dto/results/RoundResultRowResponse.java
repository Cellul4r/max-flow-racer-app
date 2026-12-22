package io.github.cellul4r.max_flow_racer.livesession.presentation.dto.results;

import java.time.Duration;
import java.time.Instant;

import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.PlayerRoundResult;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One player's line in a round's results. {@code timeTakenMillis} runs from
 * the moment the round opened to the server's verified finish, and is
 * {@code null} for a player who did not finish; {@code wrongFinalAnswers}
 * explains a Challenge Mode penalty. Nothing about the answer is shown.
 */
public record RoundResultRowResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int rank,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long playerId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String nickname,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Avatar avatar,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) RoundResultStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int points,
        Long timeTakenMillis,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int wrongFinalAnswers) {

    static RoundResultRowResponse from(PlayerRoundResult line, Participant player, Instant roundOpenedAt) {
        return new RoundResultRowResponse(line.rank(), player.id(), player.nickname().value(), player.avatar(),
                RoundResultStatus.from(line.status()), line.points(),
                line.finishedAt().map(finish -> Duration.between(roundOpenedAt, finish).toMillis()).orElse(null),
                line.incorrectFinalSubmissions());
    }
}
