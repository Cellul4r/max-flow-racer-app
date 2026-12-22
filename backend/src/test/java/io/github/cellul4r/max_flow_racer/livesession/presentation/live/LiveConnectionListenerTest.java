package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.security.Principal;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import io.github.cellul4r.max_flow_racer.livesession.application.LiveViewer;
import io.github.cellul4r.max_flow_racer.livesession.application.TrackPlayerConnectionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.LiveUpdatesGateway;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.live.InMemoryPlayerConnections;

/**
 * LS-6b, LS-6e: Spring's connect and disconnect events reach the connection
 * tracking, which keeps each player's open connections and tells the host
 * when a player comes and goes; hosts' connections are not tracked.
 */
class LiveConnectionListenerTest {
    private static final LivePrincipal ALEX = new LivePrincipal(new LiveViewer.Player(7, 3));
    private static final LivePrincipal HOST = new LivePrincipal(new LiveViewer.Host(12));

    private final InMemoryPlayerConnections connections = new InMemoryPlayerConnections();
    private final LiveUpdatesGateway live = mock(LiveUpdatesGateway.class);
    private final LiveConnectionListener listener =
            new LiveConnectionListener(new TrackPlayerConnectionUseCase(connections, live));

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

    @Test
    void needsTheTracking() {
        assertThrows(IllegalArgumentException.class, () -> new LiveConnectionListener(null));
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
