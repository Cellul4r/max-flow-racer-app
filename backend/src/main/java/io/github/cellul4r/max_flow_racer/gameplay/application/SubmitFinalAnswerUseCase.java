package io.github.cellul4r.max_flow_racer.gameplay.application;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.PlayerFinishedGateway;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.FinalAnswerReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitFinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswerChecker;

/**
 * Marks the player's final answer (GAMEPLAY-CORE US3) at the server time. A
 * correct answer finishes the attempt; a wrong one is counted (FR-083) and
 * names only the first failing part, in either mode. Both results are saved.
 * A verified finish, also a retried one, then asks whether everyone has
 * finished, so the round ends as ALL_FINISHED (FR-044); a failure there
 * reaches the player, whose retry replays the verdict and asks again.
 */
public final class SubmitFinalAnswerUseCase {
    private final AttemptActionRunner actions;
    private final FinalAnswerChecker checker;
    private final PlayerFinishedGateway playerFinished;

    public SubmitFinalAnswerUseCase(AttemptActionRunner actions, FinalAnswerChecker checker,
            PlayerFinishedGateway playerFinished) {
        if (actions == null || checker == null || playerFinished == null) {
            throw new IllegalArgumentException("Submit final answer dependencies must not be null");
        }
        this.actions = actions;
        this.checker = checker;
        this.playerFinished = playerFinished;
    }

    public FinalAnswerReply execute(long participantId, long roundId, SubmitFinalAnswer command) {
        FinalAnswerReply reply = actions.run(participantId, roundId, command,
                (attempt, now) -> attempt.submitFinalAnswer(command, checker, now));
        if (reply.status() == AttemptStatus.VERIFIED_FINISHED) {
            playerFinished.playerFinished(roundId);
        }
        return reply;
    }
}
