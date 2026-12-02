package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

/**
 * The reply to any accepted action. Receipts store it, so a retried action gets
 * the identical reply, whichever kind it is.
 */
public sealed interface AttemptResult permits AttemptReply, FinalAnswerReply {
    long revision();
}
