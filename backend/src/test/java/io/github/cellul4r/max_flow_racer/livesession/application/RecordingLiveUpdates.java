package io.github.cellul4r.max_flow_racer.livesession.application;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.LiveUpdatesGateway;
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
final class RecordingLiveUpdates implements LiveUpdatesGateway {
    private final List<Object> announced = new ArrayList<>();

    record PlayerJoined(Participant player) {
    }

    record AvatarChanged(Participant player) {
    }

    record PlayerRemoved(long sessionId, long participantId) {
    }

    record CountdownStarted(long sessionId, SessionRound round) {
    }

    record RoundEnded(RoundResultsView results) {
    }

    record GameFinished(GameResultsView results) {
    }

    record ScoreboardChanged(ScoreboardView board) {
    }

    record PlayerConnectionChanged(long sessionId, long participantId, boolean connected) {
    }

    record HostBack(long sessionId) {
    }

    record HostAway(long sessionId, HostAbsence absence) {
    }

    record GameClosed(GameResultsView results) {
    }

    /** Everything announced so far, oldest first. */
    List<Object> announced() {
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
    public void countdownStarted(long sessionId, SessionRound round) {
        announced.add(new CountdownStarted(sessionId, round));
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
