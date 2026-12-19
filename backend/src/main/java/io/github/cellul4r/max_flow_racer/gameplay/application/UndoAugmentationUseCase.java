package io.github.cellul4r.max_flow_racer.gameplay.application;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.UndoAugmentation;

/** Undoes the last move: the head goes back one step and the tail is kept, so Redo still works (GAMEPLAY-CORE US2). */
public final class UndoAugmentationUseCase {
    private final AttemptActionRunner actions;

    public UndoAugmentationUseCase(AttemptActionRunner actions) {
        if (actions == null) {
            throw new IllegalArgumentException("Attempt action runner must not be null");
        }
        this.actions = actions;
    }

    public AttemptReply execute(long participantId, long roundId, UndoAugmentation command) {
        return actions.run(participantId, roundId, command, (attempt, now) -> attempt.undo(command));
    }
}
