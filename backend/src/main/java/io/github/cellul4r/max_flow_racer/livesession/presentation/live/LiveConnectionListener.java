package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import java.security.Principal;
import java.util.Optional;

import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import io.github.cellul4r.max_flow_racer.livesession.application.LiveViewer;
import io.github.cellul4r.max_flow_racer.livesession.application.TrackPlayerConnectionUseCase;

/**
 * Hands Spring's connect and disconnect events to the connection tracking
 * (LS-6b, LS-6e). It only translates: the connection's user, set on CONNECT,
 * says which player it is, and the STOMP session ID names the connection.
 * Hosts' connections are not tracked.
 */
public final class LiveConnectionListener {
    private final TrackPlayerConnectionUseCase track;

    public LiveConnectionListener(TrackPlayerConnectionUseCase track) {
        if (track == null) {
            throw new IllegalArgumentException("Connection tracking must not be null");
        }
        this.track = track;
    }

    @EventListener
    public void onConnected(SessionConnectedEvent event) {
        String connectionId = SimpMessageHeaderAccessor.getSessionId(event.getMessage().getHeaders());
        playerOf(event.getUser()).ifPresent(player -> track.connected(player, connectionId));
    }

    @EventListener
    public void onDisconnected(SessionDisconnectEvent event) {
        playerOf(event.getUser()).ifPresent(player -> track.disconnected(player, event.getSessionId()));
    }

    private static Optional<LiveViewer.Player> playerOf(Principal user) {
        return user instanceof LivePrincipal(LiveViewer.Player player) ? Optional.of(player) : Optional.empty();
    }
}
