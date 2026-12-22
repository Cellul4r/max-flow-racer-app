package io.github.cellul4r.max_flow_racer.livesession.presentation.dto.player;

import io.github.cellul4r.max_flow_racer.livesession.application.player.HostLobbyPlayer;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One player in the host's list (LS-6e): their lobby line and whether they are
 * connected now (FR-095). Players never see {@code connected}; they get
 * {@link LobbyPlayerResponse}.
 */
public record HostLobbyPlayerResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long playerId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String nickname,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Avatar avatar,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
                description = "Whether the player has a live connection open now") boolean connected) {

    public static HostLobbyPlayerResponse from(HostLobbyPlayer line) {
        var player = line.player();
        return new HostLobbyPlayerResponse(player.id(), player.nickname().value(), player.avatar(), line.connected());
    }
}
