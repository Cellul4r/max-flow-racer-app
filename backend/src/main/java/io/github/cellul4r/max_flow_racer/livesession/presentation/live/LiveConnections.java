package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import java.security.Principal;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import io.github.cellul4r.max_flow_racer.livesession.application.LiveViewer;

/**
 * Which live connections each player has open, by STOMP session ID (LS-6b),
 * kept from Spring's connect and disconnect events. It lives in memory, which
 * fits the one backend instance the architecture runs; after a restart every
 * browser reconnects and is counted again. A player may have several tabs.
 */
public final class LiveConnections {
    private final Map<Long, Set<String>> byPlayer = new ConcurrentHashMap<>();

    @EventListener
    public void onConnected(SessionConnectedEvent event) {
        playerOf(event.getUser()).ifPresent(player -> byPlayer
                .computeIfAbsent(player, ignored -> ConcurrentHashMap.newKeySet())
                .add(SimpMessageHeaderAccessor.getSessionId(event.getMessage().getHeaders())));
    }

    @EventListener
    public void onDisconnected(SessionDisconnectEvent event) {
        playerOf(event.getUser()).ifPresent(player -> byPlayer.computeIfPresent(player, (id, sessions) -> {
            sessions.remove(event.getSessionId());
            return sessions.isEmpty() ? null : sessions;
        }));
    }

    /** The player's open connections now; empty when they have none. */
    public Set<String> of(long participantId) {
        return Set.copyOf(byPlayer.getOrDefault(participantId, Set.of()));
    }

    private static Optional<Long> playerOf(Principal user) {
        return user instanceof LivePrincipal(LiveViewer.Player player)
                ? Optional.of(player.participantId())
                : Optional.empty();
    }
}
