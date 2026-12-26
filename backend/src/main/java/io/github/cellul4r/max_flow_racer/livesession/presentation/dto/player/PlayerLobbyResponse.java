package io.github.cellul4r.max_flow_racer.livesession.presentation.dto.player;

import java.time.Instant;
import java.util.List;

import io.github.cellul4r.max_flow_racer.livesession.application.player.PlayerLobby;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A player's game screen: the game, its rounds without their problems
 * (FR-027), their own seat, and everyone in the game in join order.
 * {@code serverTime} is when the server answered, so the browser can count
 * down to the same round times as everyone else (FR-039). The host's absence
 * matches the live events: a player who opens the page late reads what
 * {@code HOST_AWAY} told the others, and nothing during the grace (FR-106).
 */
public record PlayerLobbyResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long sessionId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String title,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SessionState state,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SeatResponse me,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<LobbyPlayerResponse> players,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<RoundProgressResponse> rounds,
        @Schema(description = "Since when players wait for the host; null while the host is there, "
                + "during the first 2 minutes away, and once the game is FINISHED.")
        Instant hostAwaySince,
        @Schema(description = "When the game closes at the earliest if the host stays away; a running round ends on "
                + "its own first. Null when hostAwaySince is.")
        Instant closesAt,
        @Schema(description = "Why the game is FINISHED; null until then.") GameEndReason endReason,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant serverTime) {

    /** The player's view at the server time, which decides each round's real state. */
    public static PlayerLobbyResponse from(PlayerLobby lobby, Instant serverTime) {
        var me = lobby.me();
        var absence = me.hostAbsence().whileOpen(me.sessionState()).toldToPlayersAt(serverTime);
        return new PlayerLobbyResponse(me.participant().sessionId(), me.sessionTitle(), me.sessionState(),
                SeatResponse.from(me.participant()),
                lobby.players().stream().map(LobbyPlayerResponse::from).toList(),
                me.rounds().stream().map(round -> RoundProgressResponse.from(round, serverTime)).toList(),
                absence.since().orElse(null),
                absence.closesAt().orElse(null),
                me.endReason().orElse(null),
                serverTime);
    }
}
