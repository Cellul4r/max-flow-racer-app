package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import java.security.Principal;

import io.github.cellul4r.max_flow_racer.livesession.application.live.LiveViewer;

/**
 * The live connection's user, set on CONNECT (LS-6a). Spring keeps it with the
 * connection, so every later SUBSCRIBE and the connect and disconnect events
 * know who it is.
 */
public record LivePrincipal(LiveViewer viewer) implements Principal {

    public LivePrincipal {
        if (viewer == null) {
            throw new IllegalArgumentException("Live viewer must not be null");
        }
    }

    @Override
    public String getName() {
        return switch (viewer) {
            case LiveViewer.Player player -> "player-" + player.participantId();
            case LiveViewer.Host host -> "host-" + host.hostId();
        };
    }
}
