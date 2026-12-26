package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

import java.util.List;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.AttemptHistory;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.SavedStep;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

/**
 * Rebuilds an attempt the way the LS-3e adapter will, from only what its rows
 * keep: steps without snapshots, move replies as {revision, head}, and the
 * attempt's counters.
 */
final class RestoredCopy {

    private RestoredCopy() {
    }

    static PlayerAttempt of(PlayerAttempt original, FlowNetwork network) {
        AttemptHistory history = AttemptHistory.restore(network, savedSteps(original), original.head(),
                original.tail());
        List<CommandReceipt> receipts = original.receipts().stream()
                .map(receipt -> resaved(receipt, history))
                .toList();
        var progress = new AttemptProgress(original.revision(), original.status(),
                original.incorrectFinalSubmissions(), original.finishedAt());
        return PlayerAttempt.restore(network, original.mode(), history, progress, receipts);
    }

    /** What the step rows keep: number, parent, and move, without the snapshot. */
    static List<SavedStep> savedSteps(PlayerAttempt attempt) {
        return attempt.allSteps().stream().map(step -> new SavedStep(step.id(), step.parent(), step.move())).toList();
    }

    /** A move reply is saved as {revision, head}; its snapshot comes back from the history. */
    static CommandReceipt resaved(CommandReceipt receipt, AttemptHistory history) {
        if (receipt.reply() instanceof AttemptReply reply) {
            return new CommandReceipt(receipt.command(),
                    new AttemptReply(reply.revision(), reply.head(), history.snapshotAt(reply.head())));
        }
        return receipt;
    }
}
