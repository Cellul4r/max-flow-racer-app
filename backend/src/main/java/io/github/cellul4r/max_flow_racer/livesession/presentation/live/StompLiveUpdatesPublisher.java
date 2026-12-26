package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.CloseHostConnectionGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.live.LiveUpdatesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.live.PlayerConnectionsGateway;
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
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.player.LobbyPlayerResponse;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.player.RoundProgressResponse;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.results.GameResultsResponse;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.results.RoundResultsResponse;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.results.ScoreboardResponse;

/**
 * Sends the use cases' announcements over STOMP (LS-6): each becomes one
 * {@link LiveEvent} on the game's topic, whose data is the same JSON the
 * HTTP reads give, so browsers handle both alike. A failed send is logged
 * and never thrown: the command already succeeded, and browsers catch up
 * with the HTTP reads.
 *
 * <p>A player who was removed or left is told first, on each of their open connections, with
 * an ERROR frame, after which Spring closes the connection. The frame is
 * written on the caller's thread, before the removal is broadcast: sent
 * through the broker's threads instead, it could race the broadcast to the
 * same connection and be dropped by the close. The close itself always
 * happens; if the frame were ever lost, the browser's reconnect is refused
 * with "You're not in this game." A host whose login ended is told the same
 * way (HOST-AUTH HA-4).
 */
public final class StompLiveUpdatesPublisher implements LiveUpdatesGateway, CloseHostConnectionGateway {
    static final String REMOVED = "You were removed from this game.";
    static final String LEFT = "You left this game.";
    private static final Logger LOG = LoggerFactory.getLogger(StompLiveUpdatesPublisher.class);

    private final SimpMessageSendingOperations broker;
    private final MessageHandler toBrowsers;
    private final PlayerConnectionsGateway connections;
    private final Clock clock;

    /**
     * @param toBrowsers Spring's handler that writes a frame to one connection,
     *                   called directly so the frame is written at once
     */
    public StompLiveUpdatesPublisher(SimpMessageSendingOperations broker, MessageHandler toBrowsers,
            PlayerConnectionsGateway connections, Clock clock) {
        if (broker == null || toBrowsers == null || connections == null || clock == null) {
            throw new IllegalArgumentException("Live update dependencies must not be null");
        }
        this.broker = broker;
        this.toBrowsers = toBrowsers;
        this.connections = connections;
        this.clock = clock;
    }

    @Override
    public void playerJoined(Participant player) {
        toGame(player.sessionId(), LiveEventType.PLAYER_JOINED, LobbyPlayerResponse.from(player));
    }

    @Override
    public void avatarChanged(Participant player) {
        toGame(player.sessionId(), LiveEventType.AVATAR_CHANGED, LobbyPlayerResponse.from(player));
    }

    @Override
    public void playerRemoved(long sessionId, long participantId) {
        playerIsOut(sessionId, participantId, REMOVED);
    }

    @Override
    public void playerLeft(long sessionId, long participantId) {
        playerIsOut(sessionId, participantId, LEFT);
    }

    @Override
    public void countdownStarted(long sessionId, SessionRound round) {
        toGame(sessionId, LiveEventType.COUNTDOWN_STARTED, RoundProgressResponse.from(round, clock.instant()));
    }

    @Override
    public void countdownSkipped(long sessionId, SessionRound round) {
        toGame(sessionId, LiveEventType.COUNTDOWN_SKIPPED, RoundProgressResponse.from(round, clock.instant()));
    }

    /** Everyone on the topic gets the same results, so no player's line is marked as theirs. */
    @Override
    public void roundEnded(GameSession game, SessionRound round, RoundResults results, List<Participant> players) {
        var view = new RoundResultsView(game, round, results, players, Optional.empty());
        toGame(game.id(), LiveEventType.ROUND_ENDED, RoundResultsResponse.from(view));
    }

    @Override
    public void gameFinished(GameSession game, List<RoundResults> rounds, SessionStandings standings,
            List<Participant> players) {
        var view = new GameResultsView(game, players, rounds, standings, Optional.empty());
        toGame(game.id(), LiveEventType.GAME_FINISHED, GameResultsResponse.from(view));
    }

    /** Only the host hears the live board (owner, 2026-12-20). */
    @Override
    public void scoreboardChanged(GameSession game, RoundScoreboard scoreboard, List<Participant> players) {
        var board = ScoreboardResponse.from(new ScoreboardView(game, scoreboard, players));
        send(LiveTopics.host(game.id()), game.id(), LiveEventType.SCOREBOARD_CHANGED, board);
    }

    /** Only the host hears a player come and go (owner, 2026-12-21). */
    @Override
    public void playerConnectionChanged(long sessionId, long participantId, boolean connected) {
        send(LiveTopics.host(sessionId), sessionId, LiveEventType.PLAYER_CONNECTION,
                new PlayerConnection(participantId, connected));
    }

    /** Says only that the host is back, so its data is empty. */
    @Override
    public void hostBack(long sessionId) {
        toGame(sessionId, LiveEventType.HOST_BACK, Map.of());
    }

    @Override
    public void hostAway(long sessionId, HostAbsence absence) {
        toGame(sessionId, LiveEventType.HOST_AWAY, HostAway.from(absence));
    }

    @Override
    public void gameClosed(GameSession game, List<RoundResults> rounds, SessionStandings standings,
            List<Participant> players) {
        var view = new GameResultsView(game, players, rounds, standings, Optional.empty());
        toGame(game.id(), LiveEventType.GAME_CLOSED, GameResultsResponse.from(view));
    }

    @Override
    public void loginEnded(String connectionId) {
        tellAndClose(connectionId, LiveAccessRefusedException.LOG_IN_FIRST);
    }

    private void toGame(long sessionId, LiveEventType type, Object data) {
        send(LiveTopics.game(sessionId), sessionId, type, data);
    }

    private void send(String topic, long sessionId, LiveEventType type, Object data) {
        try {
            broker.convertAndSend(topic, new LiveEvent<>(type, sessionId, clock.instant(), data));
        } catch (MessagingException failed) {
            LOG.warn("Live event {} for game {} was not sent", type, sessionId, failed);
        }
    }

    private void playerIsOut(long sessionId, long participantId, String toldToThem) {
        connections.connectionsOf(participantId).forEach(connectionId -> tellAndClose(connectionId, toldToThem));
        toGame(sessionId, LiveEventType.PLAYER_REMOVED, new RemovedPlayer(participantId));
    }

    private void tellAndClose(String connectionId, String message) {
        StompHeaderAccessor error = StompHeaderAccessor.create(StompCommand.ERROR);
        error.setMessage(message);
        error.setSessionId(connectionId);
        error.setLeaveMutable(true);
        try {
            toBrowsers.handleMessage(MessageBuilder.createMessage(new byte[0], error.getMessageHeaders()));
        } catch (MessagingException failed) {
            LOG.warn("Live connection {} was not told \"{}\"", connectionId, message, failed);
        }
    }
}
