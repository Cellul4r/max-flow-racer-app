package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import static io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.WHISTLE;
import static io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.startedSession;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;

import io.github.cellul4r.max_flow_racer.livesession.application.results.GameResultsView;
import io.github.cellul4r.max_flow_racer.livesession.application.results.RoundResultsView;
import io.github.cellul4r.max_flow_racer.livesession.application.results.ScoreboardView;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.HostAbsence;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Nickname;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundResults;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundScoreboard;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.SessionStandings;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.live.InMemoryPlayerConnections;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.player.LobbyPlayerResponse;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.player.RoundProgressResponse;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.results.GameResultsResponse;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.results.RoundResultsResponse;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.results.ScoreboardResponse;

/** LS-6b: each announcement becomes one event on the game's topic (or the host's), in one envelope. */
class StompLiveUpdatesPublisherTest {
    private static final Instant NOW = Instant.parse("2026-12-19T10:00:00Z");
    private static final Participant ALEX = new Participant(7, 3, Nickname.of("Alex"), Avatar.STAR,
            Instant.parse("2026-12-19T09:59:00Z"));

    private final SimpMessageSendingOperations broker = mock(SimpMessageSendingOperations.class);
    private final MessageHandler toBrowsers = mock(MessageHandler.class);
    private final InMemoryPlayerConnections connections = new InMemoryPlayerConnections();
    private final StompLiveUpdatesPublisher publisher = new StompLiveUpdatesPublisher(broker, toBrowsers,
            connections, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void aNewPlayerGoesToTheirGameWithTheirLobbyLine() {
        publisher.playerJoined(ALEX);

        verify(broker).convertAndSend("/topic/games/3",
                new LiveEvent<>(LiveEventType.PLAYER_JOINED, 3, NOW, LobbyPlayerResponse.from(ALEX)));
    }

    @Test
    void aNewAvatarGoesToTheGame() {
        Participant changed = ALEX.withAvatar(Avatar.HEXAGON);

        publisher.avatarChanged(changed);

        verify(broker).convertAndSend("/topic/games/3",
                new LiveEvent<>(LiveEventType.AVATAR_CHANGED, 3, NOW, LobbyPlayerResponse.from(changed)));
    }

    @Test
    void aRemovalClosesEachOfThePlayersConnectionsBeforeItGoesToTheGame() {
        connections.opened(7, "tab-1");
        connections.opened(7, "tab-2");
        connections.opened(8, "bo");

        publisher.playerRemoved(3, 7);

        InOrder order = inOrder(toBrowsers, broker);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Message<?>> frames = ArgumentCaptor.forClass(Message.class);
        order.verify(toBrowsers, times(2)).handleMessage(frames.capture());
        order.verify(broker).convertAndSend("/topic/games/3",
                new LiveEvent<>(LiveEventType.PLAYER_REMOVED, 3, NOW, new RemovedPlayer(7)));
        List<String> closed = frames.getAllValues().stream().map(frame -> {
            StompHeaderAccessor headers = StompHeaderAccessor.wrap(frame);
            assertEquals(StompCommand.ERROR, headers.getCommand());
            assertEquals("You were removed from this game.", headers.getMessage());
            return headers.getSessionId();
        }).sorted().toList();
        assertEquals(List.of("tab-1", "tab-2"), closed);
    }

    /** HOST-AUTH HA-4: Spring closes the connection after an ERROR frame. */
    @Test
    void aHostWhoseLoginEndedIsAskedToLogInOnThatConnection() {
        publisher.loginEnded("host-tab");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Message<?>> frame = ArgumentCaptor.forClass(Message.class);
        verify(toBrowsers).handleMessage(frame.capture());
        StompHeaderAccessor headers = StompHeaderAccessor.wrap(frame.getValue());
        assertEquals(StompCommand.ERROR, headers.getCommand());
        assertEquals("Please log in first.", headers.getMessage());
        assertEquals("host-tab", headers.getSessionId());
    }

    /** FR-113: everyone else hears a removal, but the player's own tabs hear that they left. */
    @Test
    void aPlayerWhoLeftIsToldSoOnEveryConnectionBeforeTheOthersHearIt() {
        connections.opened(7, "tab-1");
        connections.opened(7, "tab-2");
        connections.opened(8, "someone-else");

        publisher.playerLeft(3, 7);

        InOrder order = inOrder(toBrowsers, broker);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Message<?>> frames = ArgumentCaptor.forClass(Message.class);
        order.verify(toBrowsers, times(2)).handleMessage(frames.capture());
        order.verify(broker).convertAndSend("/topic/games/3",
                new LiveEvent<>(LiveEventType.PLAYER_REMOVED, 3, NOW, new RemovedPlayer(7)));
        List<String> closed = frames.getAllValues().stream().map(frame -> {
            StompHeaderAccessor headers = StompHeaderAccessor.wrap(frame);
            assertEquals(StompCommand.ERROR, headers.getCommand());
            assertEquals("You left this game.", headers.getMessage());
            return headers.getSessionId();
        }).sorted().toList();
        assertEquals(List.of("tab-1", "tab-2"), closed);
    }

    /** LS-6c: the round with its countdown, start, and deadline, so every browser counts down alike. */
    @Test
    void aCountdownGoesToTheGameWithTheRoundsTimes() {
        SessionRound round = startedSession(3).rounds().getFirst();

        publisher.countdownStarted(3, round);

        verify(broker).convertAndSend("/topic/games/3",
                new LiveEvent<>(LiveEventType.COUNTDOWN_STARTED, 3, NOW, RoundProgressResponse.from(round, NOW)));
    }

    @Test
    void aSkippedCountdownGoesToTheGameWithTheRoundsNewTimes() {
        SessionRound round = startedSession(3).rounds().getFirst().skipCountdown(WHISTLE.plusSeconds(1));

        publisher.countdownSkipped(3, round);

        verify(broker).convertAndSend("/topic/games/3",
                new LiveEvent<>(LiveEventType.COUNTDOWN_SKIPPED, 3, NOW, RoundProgressResponse.from(round, NOW)));
    }

    @Test
    void anEndedRoundGoesToTheGameWithItsResults() {
        GameSession ended = startedSession(3).endRound(1, RoundEndReason.HOST, WHISTLE.plusSeconds(65));
        SessionRound round = ended.rounds().getFirst();
        RoundResults results = RoundResults.of(round, false, List.of(7L), List.of());

        publisher.roundEnded(ended, round, results, List.of(ALEX));

        RoundResultsView view = new RoundResultsView(ended, round, results, List.of(ALEX), Optional.empty());
        verify(broker).convertAndSend("/topic/games/3",
                new LiveEvent<>(LiveEventType.ROUND_ENDED, 3, NOW, RoundResultsResponse.from(view)));
    }

    @Test
    void aFinishedGameGoesToTheGameWithItsFinalResults() {
        GameSession finished = startedSession(3)
                .endRound(1, RoundEndReason.HOST, WHISTLE.plusSeconds(65))
                .startRound(2, 1, WHISTLE.plusSeconds(70))
                .endRound(2, RoundEndReason.HOST, WHISTLE.plusSeconds(140));
        List<RoundResults> rounds = finished.rounds().stream()
                .map(round -> RoundResults.of(round, false, List.of(7L), List.of()))
                .toList();
        SessionStandings standings = SessionStandings.of(List.of(7L), rounds);

        publisher.gameFinished(finished, rounds, standings, List.of(ALEX));

        GameResultsView view = new GameResultsView(finished, List.of(ALEX), rounds, standings, Optional.empty());
        verify(broker).convertAndSend("/topic/games/3",
                new LiveEvent<>(LiveEventType.GAME_FINISHED, 3, NOW, GameResultsResponse.from(view)));
    }

    /** LS-6d: only the host hears the live board; players see the ranking when the round ends. */
    @Test
    void aChangedBoardGoesToTheHostOnly() {
        SessionRound round = startedSession(3).rounds().getFirst();
        RoundResults board = RoundResults.running(round, false, List.of(7L), List.of());
        RoundScoreboard scoreboard = new RoundScoreboard(round, board, List.of(board),
                SessionStandings.of(List.of(7L), List.of(board)));

        publisher.scoreboardChanged(startedSession(3), scoreboard, List.of(ALEX));

        ScoreboardResponse expected = ScoreboardResponse.from(
                new ScoreboardView(startedSession(3), scoreboard, List.of(ALEX)));
        verify(broker).convertAndSend("/topic/games/3/host",
                new LiveEvent<>(LiveEventType.SCOREBOARD_CHANGED, 3, NOW, expected));
    }

    /** LS-6e: only the host hears a player come and go (owner, 2026-12-21). */
    @Test
    void aPlayersConnectionGoesToTheHostOnly() {
        publisher.playerConnectionChanged(3, 7, true);
        publisher.playerConnectionChanged(3, 7, false);

        InOrder order = inOrder(broker);
        order.verify(broker).convertAndSend("/topic/games/3/host",
                new LiveEvent<>(LiveEventType.PLAYER_CONNECTION, 3, NOW, new PlayerConnection(7, true)));
        order.verify(broker).convertAndSend("/topic/games/3/host",
                new LiveEvent<>(LiveEventType.PLAYER_CONNECTION, 3, NOW, new PlayerConnection(7, false)));
    }

    /** LS-7c: the host and the players hear that the host is back; the event says nothing more. */
    @Test
    void theHostBeingBackGoesToEveryone() {
        publisher.hostBack(3);

        verify(broker).convertAndSend("/topic/games/3",
                new LiveEvent<>(LiveEventType.HOST_BACK, 3, NOW, Map.of()));
    }

    /** LS-7d: since when, and when the game closes at the earliest, so a page can count down. */
    @Test
    void anAwayHostGoesToEveryoneWithWhenTheGameCloses() {
        publisher.hostAway(3, HostAbsence.since(WHISTLE));

        verify(broker).convertAndSend("/topic/games/3", new LiveEvent<>(LiveEventType.HOST_AWAY, 3, NOW,
                new HostAway(WHISTLE, WHISTLE.plusSeconds(7 * 60))));
    }

    @Test
    void aClosedGameGoesToTheGameWithTheStandingsSoFar() {
        GameSession closed = startedSession(3)
                .hostLeft(WHISTLE)
                .endRound(1, RoundEndReason.HOST, WHISTLE.plusSeconds(65))
                .closeForAbsentHost(WHISTLE.plusSeconds(7 * 60));
        List<RoundResults> rounds = List.of(RoundResults.of(closed.rounds().getFirst(), false, List.of(7L), List.of()));
        SessionStandings standings = SessionStandings.of(List.of(7L), rounds);

        publisher.gameClosed(closed, rounds, standings, List.of(ALEX));

        GameResultsView view = new GameResultsView(closed, List.of(ALEX), rounds, standings, Optional.empty());
        verify(broker).convertAndSend("/topic/games/3",
                new LiveEvent<>(LiveEventType.GAME_CLOSED, 3, NOW, GameResultsResponse.from(view)));
    }

    @Test
    void aRemovedPlayerWithNoConnectionNeedsNoClosing() {
        publisher.playerRemoved(3, 7);

        verifyNoInteractions(toBrowsers);
    }

    @Test
    void aFailedSendIsLoggedNotThrown() {
        doThrow(new MessageDeliveryException("broker down")).when(broker).convertAndSend(anyString(), any(Object.class));
        doThrow(new MessageDeliveryException("socket gone")).when(toBrowsers).handleMessage(any());
        connections.opened(7, "tab-1");

        publisher.playerJoined(ALEX);
        publisher.playerRemoved(3, 7);
    }

    @Test
    void needsItsCollaborators() {
        Clock clock = Clock.systemUTC();
        assertThrows(IllegalArgumentException.class,
                () -> new StompLiveUpdatesPublisher(null, toBrowsers, connections, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new StompLiveUpdatesPublisher(broker, null, connections, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new StompLiveUpdatesPublisher(broker, toBrowsers, null, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new StompLiveUpdatesPublisher(broker, toBrowsers, connections, null));
    }
}
