package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;

/**
 * The answer to every accepted history action (submit a move, Undo, Redo,
 * move to a step, Restart): "here is where you are now". The client
 * sends {@code revision} as its next expected revision and {@code head} as its
 * next expected head, and redraws the graph from {@code snapshot}, the player's
 * exact values (wrong Challenge values included). It carries no correctness
 * information in either mode (FR-075). A receipt stores it, so a retry gets the
 * identical answer.
 */
public record AttemptReply(long revision, Optional<StepId> head, PlayerSnapshot snapshot) implements AttemptResult {
    public AttemptReply {
        if (revision < 0 || head == null || snapshot == null) {
            throw new IllegalArgumentException("Reply needs a non-negative revision, a head, and a snapshot");
        }
    }
}
