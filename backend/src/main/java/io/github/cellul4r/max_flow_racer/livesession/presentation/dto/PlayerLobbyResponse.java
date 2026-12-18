package io.github.cellul4r.max_flow_racer.livesession.presentation.dto;

import java.time.Instant;
import java.util.List;

import io.github.cellul4r.max_flow_racer.livesession.application.PlayerLobby;
import io.github.cellul4r.max_flow_racer.livesession.domain.SessionState;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A player's game screen: the game, its rounds without their problems
 * (FR-027), their own seat, and everyone in the game in join order.
 * {@code serverTime} is when the server answered, so the browser can count
 * down to the same round times as everyone else (FR-039).
 */
public record PlayerLobbyResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long sessionId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String title,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SessionState state,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SeatResponse me,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<LobbyPlayerResponse> players,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<RoundProgressResponse> rounds,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant serverTime) {

    /** The player's view at the server time, which decides each round's real state. */
    public static PlayerLobbyResponse from(PlayerLobby lobby, Instant serverTime) {
        var me = lobby.me();
        return new PlayerLobbyResponse(me.participant().sessionId(), me.sessionTitle(), me.sessionState(),
                SeatResponse.from(me.participant()),
                lobby.players().stream().map(LobbyPlayerResponse::from).toList(),
                me.rounds().stream().map(round -> RoundProgressResponse.from(round, serverTime)).toList(),
                serverTime);
    }
}
