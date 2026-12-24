package io.github.cellul4r.max_flow_racer.livesession.application.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.live.LiveUpdatesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.results.GameResultsView;
import io.github.cellul4r.max_flow_racer.livesession.application.results.RoundResultsView;
import io.github.cellul4r.max_flow_racer.livesession.application.results.ScoreboardView;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.HostAbsence;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundResults;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundScoreboard;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.SessionStandings;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;

/**
 * Keeps every announcement in order instead of sending it (LS-6), so a
 * use-case test can check what was announced, and that nothing was when a
 * command was refused.
 */
public final class RecordingLiveUpdates implements LiveUpdatesGateway {
    private final List<Object> announced = new ArrayList<>();

    public record PlayerJoined(Participant player) {
    }

    public record AvatarChanged(Participant player) {
    }

    public record PlayerRemoved(long sessionId, long participantId) {
    }

    public record PlayerLeft(long sessionId, long participantId) {
    }

    public record CountdownStarted(long sessionId, SessionRound round) {
    }

    public record CountdownSkipped(long sessionId, SessionRound round) {
    }

    public record RoundEnded(RoundResultsView results) {
    }

    public record GameFinished(GameResultsView results) {
    }

    public record ScoreboardChanged(ScoreboardView board) {
    }

    public record PlayerConnectionChanged(long sessionId, long participantId, boolean connected) {
    }

    public record HostBack(long sessionId) {
    }

    public record HostAway(long sessionId, HostAbsence absence) {
    }

    public record GameClosed(GameResultsView results) {
    }

    /** Everything announced so far, oldest first. */
    public List<Object> announced() {
        return List.copyOf(announced);
    }

    @Override
    public void playerJoined(Participant player) {
        announced.add(new PlayerJoined(player));
    }

    @Override
    public void avatarChanged(Participant player) {
        announced.add(new AvatarChanged(player));
    }

    @Override
    public void playerRemoved(long sessionId, long participantId) {
        announced.add(new PlayerRemoved(sessionId, participantId));
    }

    @Override
    public void playerLeft(long sessionId, long participantId) {
        announced.add(new PlayerLeft(sessionId, participantId));
    }

    @Override
    public void countdownStarted(long sessionId, SessionRound round) {
        announced.add(new CountdownStarted(sessionId, round));
    }

    @Override
    public void countdownSkipped(long sessionId, SessionRound round) {
        announced.add(new CountdownSkipped(sessionId, round));
    }

    /** Recorded as the view everyone sees, so tests can compare it with the results pages' views. */
    @Override
    public void roundEnded(GameSession game, SessionRound round, RoundResults results, List<Participant> players) {
        announced.add(new RoundEnded(new RoundResultsView(game, round, results, players, Optional.empty())));
    }

    @Override
    public void gameFinished(GameSession game, List<RoundResults> rounds, SessionStandings standings,
            List<Participant> players) {
        announced.add(new GameFinished(new GameResultsView(game, players, rounds, standings, Optional.empty())));
    }

    @Override
    public void scoreboardChanged(GameSession game, RoundScoreboard scoreboard, List<Participant> players) {
        announced.add(new ScoreboardChanged(new ScoreboardView(game, scoreboard, players)));
    }

    @Override
    public void playerConnectionChanged(long sessionId, long participantId, boolean connected) {
        announced.add(new PlayerConnectionChanged(sessionId, participantId, connected));
    }

    @Override
    public void hostBack(long sessionId) {
        announced.add(new HostBack(sessionId));
    }

    @Override
    public void hostAway(long sessionId, HostAbsence absence) {
        announced.add(new HostAway(sessionId, absence));
    }

    @Override
    public void gameClosed(GameSession game, List<RoundResults> rounds, SessionStandings standings,
            List<Participant> players) {
        announced.add(new GameClosed(new GameResultsView(game, players, rounds, standings, Optional.empty())));
    }
}
