package io.github.cellul4r.max_flow_racer.gameplay.application;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RedoAugmentation;

/** Redoes the next undone move, exactly as the player entered it (GAMEPLAY-CORE US2). */
public final class RedoAugmentationUseCase {
    private final AttemptActionRunner actions;

    public RedoAugmentationUseCase(AttemptActionRunner actions) {
        if (actions == null) {
            throw new IllegalArgumentException("Attempt action runner must not be null");
        }
        this.actions = actions;
    }

    public AttemptReply execute(long participantId, long roundId, RedoAugmentation command) {
        return actions.run(participantId, roundId, command, (attempt, now) -> attempt.redo(command));
    }
}
