package io.github.cellul4r.max_flow_racer.livesession.application.results;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.application.error.game.InvalidSessionRequestException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundNotEndedException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.LobbyPlayersGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeatGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.results.LoadEndedRoundsGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;

/**
 * One ended round's results for the host or a player of the game (FR-046).
 * Every player is listed, including those who never acted, and a round that
 * has not ended has no results yet.
 */
public final class GetRoundResultsUseCase {
    private final ResultsReaders readers;

    public GetRoundResultsUseCase(LoadEndedRoundsGateway endedRounds, LobbyPlayersGateway players,
            PlayerSeatGateway seats) {
        this.readers = new ResultsReaders(endedRounds, players, seats);
    }

    public RoundResultsView forHost(long hostId, long sessionId, int roundNumber) {
        requireRoundNumber(roundNumber);
        return resultsOf(readers.forHost(hostId, sessionId), roundNumber);
    }

    public RoundResultsView forPlayer(Optional<String> seatToken, int roundNumber) {
        requireRoundNumber(roundNumber);
        return resultsOf(readers.forPlayer(seatToken), roundNumber);
    }

    /** The ended round's results from a reading; also announced when the round ends ({@code RoundEndAnnouncer}). */
    public static RoundResultsView resultsOf(ResultsReaders.Reading reading, int roundNumber) {
        SessionRound round = reading.filed().game().rounds().stream()
                .filter(candidate -> candidate.roundNumber() == roundNumber)
                .findFirst()
                .orElseThrow(RoundNotFoundException::new);
        if (!round.isEnded()) {
            throw new RoundNotEndedException();
        }
        return new RoundResultsView(reading.filed().game(), round,
                reading.filed().resultsOf(round, reading.playerIds()), reading.players(), reading.me());
    }

    private static void requireRoundNumber(int roundNumber) {
        if (roundNumber < 1) {
            throw new InvalidSessionRequestException("Round number must be positive");
        }
    }
}
