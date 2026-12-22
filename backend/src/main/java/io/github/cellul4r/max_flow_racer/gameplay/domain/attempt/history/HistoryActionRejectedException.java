package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history;

import java.io.Serial;

/**
 * An Undo, Redo, move-to-step, or Restart that cannot be done from the current
 * position, such as "Nothing to undo." The message is safe to show the player;
 * nothing changes.
 */
public final class HistoryActionRejectedException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public HistoryActionRejectedException(String message) {
        super(message);
    }
}
