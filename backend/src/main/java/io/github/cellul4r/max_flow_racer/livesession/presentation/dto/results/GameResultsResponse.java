package io.github.cellul4r.max_flow_racer.livesession.presentation.dto.results;

import java.util.List;
import java.util.Map;

import io.github.cellul4r.max_flow_racer.livesession.application.results.GameResultsView;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.PlayerRoundResult;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.PlayerStanding;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundResults;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.SessionStandings;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The game's standings: every player's points added up over the ended rounds
 * (FR-082), best first, with each round's points. Once {@code state} is
 * FINISHED these are the final results (FR-047); before, the standings so
 * far. {@code endedRounds} lists the round numbers each line's
 * {@code rounds} follows; {@code myPlayerId} marks the player's own line and
 * is {@code null} on the host's view.
 */
public record GameResultsResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long sessionId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String title,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SessionState state,
        Long myPlayerId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<Integer> endedRounds,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<StandingResponse> standings) {

    public static GameResultsResponse from(GameResultsView view) {
        Map<Long, Participant> players = RoundResultsResponse.byId(view.players());
        return new GameResultsResponse(view.game().id(), view.game().settings().title(), view.game().state(),
                view.me().orElse(null),
                view.rounds().stream().map(RoundResults::roundNumber).toList(),
                standings(view.standings(), players, view.rounds()));
    }

    /** The ranked totals, each with the player's points in every counted round; also the live board's. */
    static List<StandingResponse> standings(SessionStandings standings, Map<Long, Participant> players,
            List<RoundResults> rounds) {
        return standings.rows().stream()
                .map(line -> standing(line, players.get(line.participantId()), rounds))
                .toList();
    }

    private static StandingResponse standing(PlayerStanding line, Participant player, List<RoundResults> rounds) {
        return new StandingResponse(line.rank(), player.id(), player.nickname().value(), player.avatar(),
                line.totalPoints(),
                rounds.stream().map(round -> new RoundPointsResponse(round.roundNumber(), pointsIn(round, player)))
                        .toList());
    }

    private static int pointsIn(RoundResults round, Participant player) {
        return round.rows().stream()
                .filter(row -> row.participantId() == player.id())
                .mapToInt(PlayerRoundResult::points)
                .findFirst()
                .orElse(0);
    }
}
