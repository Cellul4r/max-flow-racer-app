package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import static org.junit.jupiter.api.Assertions.assertEquals;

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

/** LS-6b: which live connections each player has open, so a removed player's can be closed. */
class LiveConnectionsTest {
    private static final LivePrincipal ALEX = new LivePrincipal(new LiveViewer.Player(7, 3));
    private static final LivePrincipal HOST = new LivePrincipal(new LiveViewer.Host(12));

    private final LiveConnections connections = new LiveConnections();

    @Test
    void remembersEachConnectionOfAPlayer() {
        connected("tab-1", ALEX);
        connected("tab-2", ALEX);

        assertEquals(Set.of("tab-1", "tab-2"), connections.of(7));
    }

    @Test
    void forgetsAConnectionWhenItCloses() {
        connected("tab-1", ALEX);
        connected("tab-2", ALEX);

        disconnected("tab-1", ALEX);

        assertEquals(Set.of("tab-2"), connections.of(7));
    }

    @Test
    void aPlayerWithNoConnectionHasNone() {
        connected("tab-1", ALEX);
        disconnected("tab-1", ALEX);

        assertEquals(Set.of(), connections.of(7));
        assertEquals(Set.of(), connections.of(99));
    }

    @Test
    void hostsAndUnknownUsersAreNotPlayers() {
        connected("host-tab", HOST);
        connected("anonymous", null);
        connected("stranger", () -> "someone");
        disconnected("anonymous", null);

        assertEquals(Set.of(), connections.of(12));
    }

    private void connected(String sessionId, Principal user) {
        connections.onConnected(new SessionConnectedEvent(this, frameOf(sessionId), user));
    }

    private void disconnected(String sessionId, Principal user) {
        connections.onDisconnected(new SessionDisconnectEvent(this, frameOf(sessionId), sessionId,
                CloseStatus.NORMAL, user));
    }

    private static Message<byte[]> frameOf(String sessionId) {
        SimpMessageHeaderAccessor headers = SimpMessageHeaderAccessor.create();
        headers.setSessionId(sessionId);
        return MessageBuilder.createMessage(new byte[0], headers.getMessageHeaders());
    }
}
