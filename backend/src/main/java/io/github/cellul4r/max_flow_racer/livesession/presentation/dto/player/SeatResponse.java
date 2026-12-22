package io.github.cellul4r.max_flow_racer.livesession.presentation.dto.player;

import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.swagger.v3.oas.annotations.media.Schema;

/** A player's own seat. The seat token travels only in the seat cookie, never in a body. */
public record SeatResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long playerId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long sessionId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String nickname,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Avatar avatar) {

    public static SeatResponse from(Participant participant) {
        return new SeatResponse(participant.id(), participant.sessionId(), participant.nickname().value(),
                participant.avatar());
    }
}
