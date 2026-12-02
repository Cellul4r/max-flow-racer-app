package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command;

import java.util.UUID;

/**
 * The browser-made key for one player action. The browser creates it before
 * sending, so a retry after a lost reply carries the same key and gets the
 * same answer. This is the only UUID in the model: a database identity value
 * would not exist until after the server had answered.
 */
public record ClientActionId(UUID value) {
    public ClientActionId {
        if (value == null) {
            throw new IllegalArgumentException("Client action ID must not be null");
        }
    }
}
