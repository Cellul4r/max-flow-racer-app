package io.github.cellul4r.max_flow_racer.livesession.application.live;

/**
 * Who holds a live connection (LS-6a), worked out once when it connects: a
 * player of one game, or a host. It decides which game channels they may
 * listen to ({@link AllowLiveSubscriptionUseCase}).
 */
public sealed interface LiveViewer {

    /** A seated player; they hear only their own game. */
    record Player(long participantId, long sessionId) implements LiveViewer {
        public Player {
            if (participantId <= 0 || sessionId <= 0) {
                throw new IllegalArgumentException("Player and game IDs must be positive");
            }
        }
    }

    /** A host; they hear the games they own. */
    record Host(long hostId) implements LiveViewer {
        public Host {
            if (hostId <= 0) {
                throw new IllegalArgumentException("Host ID must be positive");
            }
        }
    }
}
