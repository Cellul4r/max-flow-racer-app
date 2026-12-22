package io.github.cellul4r.max_flow_racer.livesession.presentation.dto.player;

import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.swagger.v3.oas.annotations.media.Schema;

/** One player in a lobby list, as the host and the other players see them. */
public record LobbyPlayerResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long playerId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String nickname,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Avatar avatar) {

    public static LobbyPlayerResponse from(Participant participant) {
        return new LobbyPlayerResponse(participant.id(), participant.nickname().value(), participant.avatar());
    }
}
