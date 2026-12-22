package io.github.cellul4r.max_flow_racer.livesession.application.player;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.application.error.player.NotInLobbyException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.SeatNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.live.LiveUpdatesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeat;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeatGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;

/**
 * FR-003: a player changes the avatar the game gave them, only while the game
 * is in its lobby. The lobby hears the new avatar (LS-6b).
 */
public final class ChangeAvatarUseCase {
    private final PlayerSeatGateway seats;
    private final LiveUpdatesGateway live;

    public ChangeAvatarUseCase(PlayerSeatGateway seats, LiveUpdatesGateway live) {
        if (seats == null || live == null) {
            throw new IllegalArgumentException("Change avatar dependencies must not be null");
        }
        this.seats = seats;
        this.live = live;
    }

    public Participant execute(Optional<String> seatToken, Avatar avatar) {
        PlayerSeat seat = PlayerInputs.seatDigest(seatToken)
                .flatMap(seats::findActiveSeat)
                .orElseThrow(SeatNotFoundException::new);
        Avatar chosen = PlayerInputs.avatar(avatar);
        if (seat.sessionState() != SessionState.LOBBY) {
            throw NotInLobbyException.forAvatarChange();
        }
        seats.changeAvatar(seat.participant().id(), chosen);
        Participant changed = seat.participant().withAvatar(chosen);
        live.avatarChanged(changed);
        return changed;
    }
}
