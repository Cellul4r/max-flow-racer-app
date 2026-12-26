package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import java.security.Principal;
import java.util.Optional;

import org.springframework.context.event.EventListener;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;
import org.springframework.web.socket.messaging.SessionSubscribeEvent;
import org.springframework.web.socket.messaging.SessionUnsubscribeEvent;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.HostConnection;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.HostConnectionsGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.host.TrackHostPresenceUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.live.LiveChannel;
import io.github.cellul4r.max_flow_racer.livesession.application.live.LiveViewer;
import io.github.cellul4r.max_flow_racer.livesession.application.live.TrackPlayerConnectionUseCase;

/**
 * Hands Spring's connection events to the tracking (LS-6b, LS-6e, LS-7c). It
 * only translates: the connection's user, set on CONNECT, says who it is, and
 * the STOMP session ID names the connection.
 *
 * <ul>
 * <li>A player's connects and disconnects go to the player connection
 * tracking.</li>
 * <li>A host's subscriptions to a game's host channel, their unsubscribes, and
 * their disconnects go to the host presence tracking: the host is present for
 * a game while they watch its host channel (owner, 2026-12-22). Spring
 * publishes a subscribe event only for a SUBSCRIBE that
 * {@link LiveAccessInterceptor} let through, so another host's game never
 * counts.</li>
 * <li>The connections of hosts who logged in are listed with their login, so
 * they can be closed when it ends (HOST-AUTH HA-4).</li>
 * </ul>
 */
public final class LiveConnectionListener {
    private final TrackPlayerConnectionUseCase trackPlayers;
    private final TrackHostPresenceUseCase trackHosts;
    private final HostConnectionsGateway hostConnections;

    public LiveConnectionListener(TrackPlayerConnectionUseCase trackPlayers, TrackHostPresenceUseCase trackHosts,
            HostConnectionsGateway hostConnections) {
        if (trackPlayers == null || trackHosts == null || hostConnections == null) {
            throw new IllegalArgumentException("Connection tracking must not be null");
        }
        this.trackPlayers = trackPlayers;
        this.trackHosts = trackHosts;
        this.hostConnections = hostConnections;
    }

    @EventListener
    public void onConnected(SessionConnectedEvent event) {
        String connectionId = SimpMessageHeaderAccessor.getSessionId(event.getMessage().getHeaders());
        playerOf(event.getUser()).ifPresent(player -> trackPlayers.connected(player, connectionId));
        loginOf(event.getUser())
                .ifPresent(login -> hostConnections.opened(new HostConnection(connectionId, login)));
    }

    @EventListener
    public void onSubscribed(SessionSubscribeEvent event) {
        hostOf(event.getUser()).ifPresent(host -> {
            Message<byte[]> frame = event.getMessage();
            LiveTopics.parse(SimpMessageHeaderAccessor.getDestination(frame.getHeaders()))
                    .filter(LiveChannel::hostOnly)
                    .ifPresent(channel -> trackHosts.watching(host, channel.sessionId(), connectionOf(frame),
                            subscriptionOf(frame)));
        });
    }

    @EventListener
    public void onUnsubscribed(SessionUnsubscribeEvent event) {
        hostOf(event.getUser()).ifPresent(host -> trackHosts.stoppedWatching(host,
                connectionOf(event.getMessage()), subscriptionOf(event.getMessage())));
    }

    @EventListener
    public void onDisconnected(SessionDisconnectEvent event) {
        playerOf(event.getUser()).ifPresent(player -> trackPlayers.disconnected(player, event.getSessionId()));
        hostOf(event.getUser()).ifPresent(host -> trackHosts.disconnected(host, event.getSessionId()));
        hostConnections.closed(event.getSessionId());
    }

    private static String connectionOf(Message<byte[]> frame) {
        return SimpMessageHeaderAccessor.getSessionId(frame.getHeaders());
    }

    private static String subscriptionOf(Message<byte[]> frame) {
        return SimpMessageHeaderAccessor.getSubscriptionId(frame.getHeaders());
    }

    private static Optional<LiveViewer.Player> playerOf(Principal user) {
        return user instanceof LivePrincipal live && live.viewer() instanceof LiveViewer.Player player
                ? Optional.of(player)
                : Optional.empty();
    }

    private static Optional<String> loginOf(Principal user) {
        return user instanceof LivePrincipal live ? live.loginId() : Optional.empty();
    }

    private static Optional<LiveViewer.Host> hostOf(Principal user) {
        return user instanceof LivePrincipal live && live.viewer() instanceof LiveViewer.Host host
                ? Optional.of(host)
                : Optional.empty();
    }
}
