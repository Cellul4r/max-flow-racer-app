package io.github.cellul4r.max_flow_racer.livesession.application.live;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.game.LoadGameSessionGateway;

/**
 * Decides whether a live viewer may listen to a channel (LS-6a): a player
 * hears only the everybody channel of their own game; a host hears both
 * channels of a game they own.
 */
public final class AllowLiveSubscriptionUseCase {
    private final LoadGameSessionGateway sessions;

    public AllowLiveSubscriptionUseCase(LoadGameSessionGateway sessions) {
        if (sessions == null) {
            throw new IllegalArgumentException("Live subscription dependencies must not be null");
        }
        this.sessions = sessions;
    }

    public boolean allows(LiveViewer viewer, LiveChannel channel) {
        if (viewer == null || channel == null) {
            throw new IllegalArgumentException("Viewer and channel must not be null");
        }
        return switch (viewer) {
            case LiveViewer.Player player -> !channel.hostOnly() && player.sessionId() == channel.sessionId();
            case LiveViewer.Host host -> sessions.findByIdAndHostId(channel.sessionId(), host.hostId()).isPresent();
        };
    }
}
