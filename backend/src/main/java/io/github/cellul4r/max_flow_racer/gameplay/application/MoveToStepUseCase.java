package io.github.cellul4r.max_flow_racer.gameplay.application;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.MoveToStep;

/** Continues from any move on the visible history, or from Start, keeping later moves for Redo (GAMEPLAY-CORE US4). */
public final class MoveToStepUseCase {
    private final AttemptActionRunner actions;

    public MoveToStepUseCase(AttemptActionRunner actions) {
        if (actions == null) {
            throw new IllegalArgumentException("Attempt action runner must not be null");
        }
        this.actions = actions;
    }

    public AttemptReply execute(long participantId, long roundId, MoveToStep command) {
        return actions.run(participantId, roundId, command, (attempt, now) -> attempt.moveTo(command));
    }
}
