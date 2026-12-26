package io.github.cellul4r.max_flow_racer.livesession.application.player;

import java.time.Clock;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
 * cookie for a removed seat is ignored, so that player joins as new. Only a
 * new seat is announced to the lobby (LS-6b); a browser getting its seat back
 * is not news.
 *
 * <p>A browser sits in one game at a time, because the new cookie replaces the
 * old one. So a player who joins from another game leaves that game's lobby:
 * nobody could ever come back to the old seat, and it would keep a place and a
 * nickname. In a game that has started the seat stays, with its results. The
 * new seat comes first, so a refused join costs the player nothing.
 */
public final class JoinSessionUseCase {
    private static final Logger LOG = LoggerFactory.getLogger(JoinSessionUseCase.class);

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
        Optional<Participant> current = PlayerInputs.seatDigest(seatToken)
                .flatMap(seats::findActiveSeat)
                .map(PlayerSeat::participant);
        if (current.isPresent() && isInGame(current.get(), code)) {
            return new JoinedSeat(current.get(), Optional.empty());
        }
        SeatToken token = tokens.next();
        var seat = new NewParticipant(name, avatars.next(), token.digest(), clock.instant());
        Participant joined = lobbies.join(code, seat).participantOrThrow();
        live.playerJoined(joined);
        current.ifPresent(this::leaveOldLobby);
        return new JoinedSeat(joined, Optional.of(token));
    }

    /** True when the seat is in the open game using this code. */
    private boolean isInGame(Participant seat, JoinCode code) {
        return lobbies.findOpenLobby(code).filter(lobby -> lobby.sessionId() == seat.sessionId()).isPresent();
    }

    /** The new seat is saved by now, so a failure here is logged: an error would keep its cookie from the player. */
    private void leaveOldLobby(Participant old) {
        try {
            if (lobbies.leaveLobby(old.sessionId(), old.id(), clock.instant())) {
                live.playerRemoved(old.sessionId(), old.id());
            }
        } catch (RuntimeException failed) {
            LOG.warn("Player {} joined another game but kept their place in game {}", old.id(), old.sessionId(),
                    failed);
        }
    }
}
