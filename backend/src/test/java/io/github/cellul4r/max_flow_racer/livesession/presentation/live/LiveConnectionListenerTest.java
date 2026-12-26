package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;
import org.springframework.web.socket.messaging.SessionSubscribeEvent;
import org.springframework.web.socket.messaging.SessionUnsubscribeEvent;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.HostConnection;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.HostPresenceGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.live.LiveUpdatesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.host.HostPresenceLocks;
import io.github.cellul4r.max_flow_racer.livesession.application.host.TrackHostPresenceUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.live.LiveViewer;
import io.github.cellul4r.max_flow_racer.livesession.application.live.TrackPlayerConnectionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.live.InMemoryHostConnections;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.live.InMemoryHostWatchers;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.live.InMemoryPlayerConnections;

/**
 * LS-6b, LS-6e: Spring's connect and disconnect events reach the connection
 * tracking, which keeps each player's open connections and tells the host
 * when a player comes and goes. LS-7c: a host's subscriptions to a game's
 * host channel, their unsubscribes, and their disconnects reach the host
 * presence tracking; nothing else a host does is tracked.
 */
class LiveConnectionListenerTest {
    private static final LivePrincipal ALEX = new LivePrincipal(new LiveViewer.Player(7, 3));
    private static final LivePrincipal HOST = new LivePrincipal(new LiveViewer.Host(12));
    private static final LivePrincipal LOGGED_IN_HOST =
            new LivePrincipal(new LiveViewer.Host(12), Optional.of("login-1"));

    private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");

    private final InMemoryPlayerConnections connections = new InMemoryPlayerConnections();
    private final LiveUpdatesGateway live = mock(LiveUpdatesGateway.class);
    private final HostPresenceGateway presence = mock(HostPresenceGateway.class);
    private final TrackHostPresenceUseCase trackHosts = new TrackHostPresenceUseCase(new InMemoryHostWatchers(),
            presence, new HostPresenceLocks(), live, Clock.fixed(NOW, ZoneOffset.UTC));
    private final InMemoryHostConnections hostPages = new InMemoryHostConnections();
    private final LiveConnectionListener listener = new LiveConnectionListener(
            new TrackPlayerConnectionUseCase(connections, live), trackHosts, hostPages);

    @Test
    void remembersEachConnectionOfAPlayer() {
        connected("tab-1", ALEX);
        connected("tab-2", ALEX);

        assertEquals(Set.of("tab-1", "tab-2"), connections.connectionsOf(7));
        verify(live).playerConnectionChanged(3, 7, true);
    }

    @Test
    void forgetsAConnectionWhenItCloses() {
        connected("tab-1", ALEX);
        connected("tab-2", ALEX);

        disconnected("tab-1", ALEX);

        assertEquals(Set.of("tab-2"), connections.connectionsOf(7));
    }

    @Test
    void aPlayerWithNoConnectionHasNone() {
        connected("tab-1", ALEX);
        disconnected("tab-1", ALEX);

        assertEquals(Set.of(), connections.connectionsOf(7));
        assertEquals(Set.of(), connections.connectionsOf(99));
        verify(live).playerConnectionChanged(3, 7, false);
    }

    @Test
    void hostsAndUnknownUsersAreNotPlayers() {
        connected("host-tab", HOST);
        connected("anonymous", null);
        connected("stranger", () -> "someone");
        disconnected("anonymous", null);

        assertEquals(Set.of(), connections.connectionsOf(12));
        verifyNoInteractions(live);
    }

    /** HOST-AUTH HA-4: so it can be closed when the login ends. */
    @Test
    void remembersAHostPageWithItsLoginUntilItCloses() {
        connected("host-tab", LOGGED_IN_HOST);
        assertEquals(List.of(new HostConnection("host-tab", "login-1")), hostPages.open());

        disconnected("host-tab", LOGGED_IN_HOST);
        assertEquals(List.of(), hostPages.open());
    }

    /** Neither has a login that could end. */
    @Test
    void playersAndTheDevelopmentHostHaveNoLoginToRemember() {
        connected("alex-tab", ALEX);
        connected("host-tab", HOST);

        assertEquals(List.of(), hostPages.open());
    }

    @Test
    void aHostWatchingAGamesHostChannelIsPresentUntilTheirConnectionCloses() {
        subscribed("host-tab", "sub-0", "/topic/games/5/host", HOST);
        verify(presence).hostReturned(5, 12);

        disconnected("host-tab", HOST);
        verify(presence).hostLeft(5, 12, NOW);
    }

    @Test
    void aHostUnsubscribingFromTheHostChannelLeavesTheGame() {
        subscribed("host-tab", "sub-0", "/topic/games/5/host", HOST);

        unsubscribed("host-tab", "sub-0", HOST);

        verify(presence).hostLeft(5, 12, NOW);
    }

    @Test
    void onlyAHostOnAGamesHostChannelIsTracked() {
        subscribed("host-tab", "sub-0", "/topic/games/5", HOST);
        subscribed("host-tab", "sub-1", "/user/queue/seat", HOST);
        subscribed("alex-tab", "sub-0", "/topic/games/5/host", ALEX);
        subscribed("anonymous", "sub-0", "/topic/games/5/host", null);
        unsubscribed("host-tab", "sub-0", HOST);
        disconnected("host-tab", HOST);

        verifyNoInteractions(presence);
    }

    @Test
    void aPlayersUnsubscribeIsNotAHostLeaving() {
        subscribed("host-tab", "sub-0", "/topic/games/5/host", HOST);

        unsubscribed("host-tab", "sub-0", ALEX);

        verify(presence, never()).hostLeft(anyLong(), anyLong(), any());
    }

    @Test
    void needsTheTracking() {
        TrackPlayerConnectionUseCase trackPlayers = new TrackPlayerConnectionUseCase(connections, live);

        assertThrows(IllegalArgumentException.class, () -> new LiveConnectionListener(null, trackHosts, hostPages));
        assertThrows(IllegalArgumentException.class, () -> new LiveConnectionListener(trackPlayers, null, hostPages));
        assertThrows(IllegalArgumentException.class, () -> new LiveConnectionListener(trackPlayers, trackHosts, null));
    }

    private void subscribed(String sessionId, String subscriptionId, String destination, Principal user) {
        StompHeaderAccessor frame = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        frame.setSessionId(sessionId);
        frame.setSubscriptionId(subscriptionId);
        frame.setDestination(destination);
        listener.onSubscribed(new SessionSubscribeEvent(this,
                MessageBuilder.createMessage(new byte[0], frame.getMessageHeaders()), user));
    }

    private void unsubscribed(String sessionId, String subscriptionId, Principal user) {
        StompHeaderAccessor frame = StompHeaderAccessor.create(StompCommand.UNSUBSCRIBE);
        frame.setSessionId(sessionId);
        frame.setSubscriptionId(subscriptionId);
        listener.onUnsubscribed(new SessionUnsubscribeEvent(this,
                MessageBuilder.createMessage(new byte[0], frame.getMessageHeaders()), user));
    }

    private void connected(String sessionId, Principal user) {
        listener.onConnected(new SessionConnectedEvent(this, frameOf(sessionId), user));
    }

    private void disconnected(String sessionId, Principal user) {
        listener.onDisconnected(new SessionDisconnectEvent(this, frameOf(sessionId), sessionId,
                CloseStatus.NORMAL, user));
    }

    private static Message<byte[]> frameOf(String sessionId) {
        SimpMessageHeaderAccessor headers = SimpMessageHeaderAccessor.create();
        headers.setSessionId(sessionId);
        return MessageBuilder.createMessage(new byte[0], headers.getMessageHeaders());
    }
}
