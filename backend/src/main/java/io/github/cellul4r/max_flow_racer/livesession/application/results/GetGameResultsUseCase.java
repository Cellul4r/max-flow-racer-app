package io.github.cellul4r.max_flow_racer.livesession.application.results;

import java.util.List;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.LobbyPlayersGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeatGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.results.LoadEndedRoundsGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundResults;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.SessionStandings;

/**
 * The game's standings for the host or a player: every player's points in
 * each ended round and their total (FR-082). Once the game has FINISHED these
 * are its final results (FR-047); before any round has ended everyone has 0.
 */
public final class GetGameResultsUseCase {
    private final ResultsReaders readers;

    public GetGameResultsUseCase(LoadEndedRoundsGateway endedRounds, LobbyPlayersGateway players,
            PlayerSeatGateway seats) {
        this.readers = new ResultsReaders(endedRounds, players, seats);
    }

    public GameResultsView forHost(long hostId, long sessionId) {
        return standingsOf(readers.forHost(hostId, sessionId));
    }

    public GameResultsView forPlayer(Optional<String> seatToken) {
        return standingsOf(readers.forPlayer(seatToken));
    }

    /** The game's results from a reading; also announced when the game finishes ({@code RoundEndAnnouncer}). */
    public static GameResultsView standingsOf(ResultsReaders.Reading reading) {
        List<Long> playerIds = reading.playerIds();
        List<RoundResults> rounds = reading.filed().allResults(playerIds);
        return new GameResultsView(reading.filed().game(), reading.players(), rounds,
                SessionStandings.of(playerIds, rounds), reading.me());
    }
}
