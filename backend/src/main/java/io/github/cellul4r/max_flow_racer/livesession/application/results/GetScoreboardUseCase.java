package io.github.cellul4r.max_flow_racer.livesession.application.results;

import java.util.ArrayList;
import java.util.List;

import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.InvalidSessionRequestException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundNotStartedException;
import io.github.cellul4r.max_flow_racer.livesession.application.game.SessionInputIds;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.LobbyPlayersGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.results.EndedRounds;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.results.LoadScoreboardGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.results.ScoreboardSource;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundResults;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundScoreboard;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.SessionStandings;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;

/**
 * FR-081, LS-6d: the host's live board for a round, which a reloaded page
 * reads at once and {@link ScoreboardAnnouncer} sends after each finish. A
 * running round shows its finishers scored and the rest racing, with the
 * game's totals counting this round's points; an ended round shows its
 * results. A game hosted by someone else looks missing, as everywhere else.
 */
public final class GetScoreboardUseCase {
    private final LoadScoreboardGateway scoreboards;
    private final LobbyPlayersGateway players;

    public GetScoreboardUseCase(LoadScoreboardGateway scoreboards, LobbyPlayersGateway players) {
        if (scoreboards == null || players == null) {
            throw new IllegalArgumentException("Scoreboard dependencies must not be null");
        }
        this.scoreboards = scoreboards;
        this.players = players;
    }

    public ScoreboardView forHost(long hostId, long sessionId, int roundNumber) {
        SessionInputIds.requirePositive(hostId, "Host ID");
        SessionInputIds.requirePositive(sessionId, "Session ID");
        if (roundNumber < 1) {
            throw new InvalidSessionRequestException("Round number must be positive");
        }
        ScoreboardSource source = scoreboards.findScoreboard(sessionId, roundNumber)
                .filter(found -> found.filed().game().hostId() == hostId)
                .orElseThrow(GameSessionNotFoundException::new);
        return boardOf(source, players.findActiveBySession(sessionId), roundNumber);
    }

    /** The round's board from what was read; also announced after each finish. */
    static ScoreboardView boardOf(ScoreboardSource source, List<Participant> activePlayers, int roundNumber) {
        EndedRounds filed = source.filed();
        SessionRound round = filed.game().rounds().stream()
                .filter(candidate -> candidate.roundNumber() == roundNumber)
                .findFirst()
                .orElseThrow(RoundNotFoundException::new);
        if (!round.isStarted()) {
            throw new RoundNotStartedException();
        }
        List<Long> playerIds = activePlayers.stream().map(Participant::id).toList();
        List<RoundResults> counted = new ArrayList<>(filed.allResults(playerIds));
        RoundResults board;
        if (round.isEnded()) {
            board = filed.resultsOf(round, playerIds);
        } else {
            board = RoundResults.running(round, filed.game().settings().penaltiesEnabled(), playerIds,
                    source.roundAttempts());
            counted.add(board);
        }
        var scoreboard = new RoundScoreboard(round, board, counted, SessionStandings.of(playerIds, counted));
        return new ScoreboardView(filed.game(), scoreboard, activePlayers);
    }
}
