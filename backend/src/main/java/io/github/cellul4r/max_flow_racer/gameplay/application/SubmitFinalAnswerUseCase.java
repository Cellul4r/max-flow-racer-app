package io.github.cellul4r.max_flow_racer.gameplay.application;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.FinalAnswerReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitFinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswerChecker;

/**
 * Marks the player's final answer (GAMEPLAY-CORE US3) at the server time. A
 * correct answer finishes the attempt; a wrong one is counted (FR-083) and
 * names only the first failing part, in either mode. Both results are saved.
 */
public final class SubmitFinalAnswerUseCase {
    private final AttemptActionRunner actions;
    private final FinalAnswerChecker checker;

    public SubmitFinalAnswerUseCase(AttemptActionRunner actions, FinalAnswerChecker checker) {
        if (actions == null || checker == null) {
            throw new IllegalArgumentException("Submit final answer dependencies must not be null");
        }
        this.actions = actions;
        this.checker = checker;
    }

    public FinalAnswerReply execute(long participantId, long roundId, SubmitFinalAnswer command) {
        return actions.run(participantId, roundId, command,
                (attempt, now) -> attempt.submitFinalAnswer(command, checker, now));
    }
}
