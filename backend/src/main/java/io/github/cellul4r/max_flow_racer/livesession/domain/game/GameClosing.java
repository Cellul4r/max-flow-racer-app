package io.github.cellul4r.max_flow_racer.livesession.domain.game;

import java.time.Instant;

/**
 * When and why a game closed before its last round was played (LS-8a). A game
 * that played every round was not closed: it is COMPLETED when that round ends.
 */
public record GameClosing(Instant at, GameEndReason reason) {

    public GameClosing {
        if (at == null || reason == null) {
            throw new IllegalArgumentException("A closing needs a time and a reason");
        }
        if (reason == GameEndReason.COMPLETED) {
            throw new IllegalArgumentException("A completed game was not closed");
        }
    }
}
