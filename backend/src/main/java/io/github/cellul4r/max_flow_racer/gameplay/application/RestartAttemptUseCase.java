package io.github.cellul4r.max_flow_racer.gameplay.application;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RestartAttempt;

/** Restarts from the original graph and clears Redo; Challenge Mode only (GAMEPLAY-CORE US2, FR-069). */
public final class RestartAttemptUseCase {
    private final AttemptActionRunner actions;

    public RestartAttemptUseCase(AttemptActionRunner actions) {
        if (actions == null) {
            throw new IllegalArgumentException("Attempt action runner must not be null");
        }
        this.actions = actions;
    }

    public AttemptReply execute(long participantId, long roundId, RestartAttempt command) {
        return actions.run(participantId, roundId, command, (attempt, now) -> attempt.restart(command));
    }
}
