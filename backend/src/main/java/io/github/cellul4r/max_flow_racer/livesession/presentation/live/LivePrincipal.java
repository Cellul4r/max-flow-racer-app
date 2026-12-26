package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import java.security.Principal;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.application.live.LiveViewer;

/**
 * The live connection's user, set on CONNECT (LS-6a). Spring keeps it with the
 * connection, so every later SUBSCRIBE and the connect and disconnect events
 * know who it is. A host also keeps the ID of the login they connected with,
 * so the connection can be closed when that login ends (HOST-AUTH HA-4).
 */
public record LivePrincipal(LiveViewer viewer, Optional<String> loginId) implements Principal {

    public LivePrincipal {
        if (viewer == null || loginId == null) {
            throw new IllegalArgumentException("Live viewer and login must not be null");
        }
    }

    /** A player, or a development host: nobody who logged in. */
    public LivePrincipal(LiveViewer viewer) {
        this(viewer, Optional.empty());
    }

    @Override
    public String getName() {
        return switch (viewer) {
            case LiveViewer.Player player -> "player-" + player.participantId();
            case LiveViewer.Host host -> "host-" + host.hostId();
        };
    }
}
