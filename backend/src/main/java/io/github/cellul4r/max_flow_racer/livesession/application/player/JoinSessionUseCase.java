package io.github.cellul4r.max_flow_racer.livesession.application.player;

import java.time.Clock;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.live.LiveUpdatesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.JoinLobbyGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeat;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeatGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.AvatarPicker;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.NewParticipant;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Nickname;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatToken;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatTokenGenerator;

/**
 * FR-003 step 2, FR-031: a player joins a game's lobby with its PIN and a
 * nickname. A new player gets a random avatar and a new seat token for their
 * cookie. A browser whose cookie already holds a seat in this game gets that
 * seat back instead, even after the game started (FR-037 reconnection). A
 * cookie for a removed seat or another game is ignored, so that player joins
 * as new. Only a new seat is announced to the lobby (LS-6b); a browser getting
 * its seat back is not news.
 */
public final class JoinSessionUseCase {
    private final JoinLobbyGateway lobbies;
    private final PlayerSeatGateway seats;
    private final SeatTokenGenerator tokens;
    private final AvatarPicker avatars;
    private final Clock clock;
    private final LiveUpdatesGateway live;

    public JoinSessionUseCase(JoinLobbyGateway lobbies, PlayerSeatGateway seats, SeatTokenGenerator tokens,
            AvatarPicker avatars, Clock clock, LiveUpdatesGateway live) {
        if (lobbies == null || seats == null || tokens == null || avatars == null || clock == null
                || live == null) {
            throw new IllegalArgumentException("Join session dependencies must not be null");
        }
        this.lobbies = lobbies;
        this.seats = seats;
        this.tokens = tokens;
        this.avatars = avatars;
        this.clock = clock;
        this.live = live;
    }

    public JoinedSeat execute(String joinCode, String nickname, Optional<String> seatToken) {
        JoinCode code = PlayerInputs.joinCode(joinCode);
        Nickname name = PlayerInputs.nickname(nickname);
        Optional<Participant> existing = existingSeatIn(code, seatToken);
        if (existing.isPresent()) {
            return new JoinedSeat(existing.get(), Optional.empty());
        }
        SeatToken token = tokens.next();
        var seat = new NewParticipant(name, avatars.next(), token.digest(), clock.instant());
        Participant joined = lobbies.join(code, seat).participantOrThrow();
        live.playerJoined(joined);
        return new JoinedSeat(joined, Optional.of(token));
    }

    /** The browser's active seat, when its cookie holds one in the open game using this code. */
    private Optional<Participant> existingSeatIn(JoinCode code, Optional<String> seatToken) {
        return PlayerInputs.seatDigest(seatToken)
                .flatMap(seats::findActiveSeat)
                .map(PlayerSeat::participant)
                .filter(participant -> lobbies.findOpenLobby(code)
                        .filter(lobby -> lobby.sessionId() == participant.sessionId())
                        .isPresent());
    }
}
