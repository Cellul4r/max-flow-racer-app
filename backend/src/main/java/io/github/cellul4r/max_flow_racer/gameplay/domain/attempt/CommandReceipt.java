package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.AttemptCommand;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitFinalAnswer;

/**
 * One accepted action and the reply it got, kept so a retry gets the same
 * reply (FR-111, NFR-012). A final answer is answered with a
 * {@link FinalAnswerReply}, every history action with an {@link AttemptReply};
 * a mismatched pair, which only damaged saved data could give, is refused here
 * rather than failing later on a retry.
 */
public record CommandReceipt(AttemptCommand command, AttemptResult reply) {

    public CommandReceipt {
        if (command == null || reply == null) {
            throw new IllegalArgumentException("Receipt command and reply must not be null");
        }
        boolean finalAnswer = command instanceof SubmitFinalAnswer;
        if (finalAnswer != reply instanceof FinalAnswerReply) {
            throw new IllegalArgumentException("Receipt reply does not fit its command: " + command.getClass()
                    .getSimpleName() + " with " + reply.getClass().getSimpleName());
        }
    }
}
