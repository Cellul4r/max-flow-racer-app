package io.github.cellul4r.max_flow_racer.livesession.application;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.application.error.NotInLobbyException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.SeatNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.PlayerSeat;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.PlayerSeatGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.SessionState;

/** FR-003: a player changes the avatar the game gave them, only while the game is in its lobby. */
public final class ChangeAvatarUseCase {
    private final PlayerSeatGateway seats;

    public ChangeAvatarUseCase(PlayerSeatGateway seats) {
        if (seats == null) {
            throw new IllegalArgumentException("Change avatar dependencies must not be null");
        }
        this.seats = seats;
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
        return seat.participant().withAvatar(chosen);
    }
}
