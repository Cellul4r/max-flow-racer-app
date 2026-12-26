package io.github.cellul4r.max_flow_racer.livesession.presentation.dto.player;

import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.swagger.v3.oas.annotations.media.Schema;

/** The avatar a player picked. A missing one is answered by the use case with "Choose an avatar." */
public record ChangeAvatarRequest(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) Avatar avatar) {
}
