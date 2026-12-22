package io.github.cellul4r.max_flow_racer.livesession.application.results;

import java.util.List;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.SeatNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.game.SessionInputIds;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.LobbyPlayersGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeat;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeatGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.results.EndedRounds;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.results.LoadEndedRoundsGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.player.PlayerInputs;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;

/**
 * Who may read a game's results, shared by the two results use cases: its
 * host, or a player with an active seat in it. Either way the reader gets the
 * game's ended rounds and its players in join order.
 */
public final class ResultsReaders {
    private final LoadEndedRoundsGateway endedRounds;
    private final LobbyPlayersGateway players;
    private final PlayerSeatGateway seats;

    ResultsReaders(LoadEndedRoundsGateway endedRounds, LobbyPlayersGateway players, PlayerSeatGateway seats) {
        if (endedRounds == null || players == null || seats == null) {
            throw new IllegalArgumentException("Results dependencies must not be null");
        }
        this.endedRounds = endedRounds;
        this.players = players;
        this.seats = seats;
    }

    /** What one reader sees: the ended rounds, the players, and the reader if they are a player. */
    public record Reading(EndedRounds filed, List<Participant> players, Optional<Long> me) {

        List<Long> playerIds() {
            return players.stream().map(Participant::id).toList();
        }
    }

    /** A game hosted by someone else looks missing, as everywhere else. */
    Reading forHost(long hostId, long sessionId) {
        SessionInputIds.requirePositive(hostId, "Host ID");
        SessionInputIds.requirePositive(sessionId, "Session ID");
        EndedRounds filed = endedRounds.findEndedRounds(sessionId)
                .filter(found -> found.game().hostId() == hostId)
                .orElseThrow(GameSessionNotFoundException::new);
        return new Reading(filed, players.findActiveBySession(sessionId), Optional.empty());
    }

    Reading forPlayer(Optional<String> seatToken) {
        PlayerSeat me = PlayerInputs.seatDigest(seatToken)
                .flatMap(seats::findActiveSeat)
                .orElseThrow(SeatNotFoundException::new);
        long sessionId = me.participant().sessionId();
        EndedRounds filed = endedRounds.findEndedRounds(sessionId).orElseThrow(SeatNotFoundException::new);
        return new Reading(filed, players.findActiveBySession(sessionId), Optional.of(me.participant().id()));
    }
}
