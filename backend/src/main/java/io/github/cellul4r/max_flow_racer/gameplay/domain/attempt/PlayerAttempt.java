package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.AttemptCommand;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.MoveToStep;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RedoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RestartAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitFinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.UndoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswerChecker;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswerFailure;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.MoveValidation;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

/**
 * One player's attempt at one round: the aggregate root and the only way to
 * change an attempt. It keeps the move history ({@link AttemptHistory}), a
 * revision that goes up by one on every accepted action and never goes down
 * (NFR-016), the status, and the receipts that make retries safe (FR-111,
 * NFR-012). Every action runs the same guard order (see {@code execute}).
 *
 * <p>The mode's {@link MoveValidation} is passed to {@link #submit}, and the
 * {@link FinalAnswerChecker} and the server time to {@link #submitFinalAnswer},
 * rather than stored, so the attempt stays plain state plus rules and the use
 * case decides which collaborators fit the round.
 */
public final class PlayerAttempt {
    private final FlowNetwork network;
    private final GameMode mode;
    private final CommandReceipts receipts = new CommandReceipts();
    private AttemptHistory history;
    private long revision;
    private AttemptStatus status = AttemptStatus.SOLVING;
    private int incorrectFinalSubmissions;
    private Optional<Instant> finishedAt = Optional.empty();

    private PlayerAttempt(FlowNetwork network, GameMode mode) {
        this.network = network;
        this.mode = mode;
        this.history = AttemptHistory.start(network);
    }

    public static PlayerAttempt start(FlowNetwork network, GameMode mode) {
        if (network == null || mode == null) {
            throw new IllegalArgumentException("Network and mode must not be null");
        }
        return new PlayerAttempt(network, mode);
    }

    public AttemptReply submit(SubmitAugmentation command, MoveValidation validation) {
        if (validation == null) {
            throw new IllegalArgumentException("Move validation must not be null");
        }
        return change(command, current -> {
            requireHead(command.expectedHead());
            validation.validate(network, current.headSnapshot(), command.move());
            return current.append(command.move());
        });
    }

    public AttemptReply undo(UndoAugmentation command) {
        return change(command, AttemptHistory::undo);
    }

    public AttemptReply redo(RedoAugmentation command) {
        return change(command, AttemptHistory::redo);
    }

    public AttemptReply moveTo(MoveToStep command) {
        return change(command, current -> current.moveTo(command.target()));
    }

    public AttemptReply restart(RestartAttempt command) {
        return change(command, current -> {
            if (mode != GameMode.CHALLENGE) {
                throw new HistoryActionRejectedException("Restart is only available in Challenge Mode.");
            }
            return current.restart();
        });
    }

    /**
     * Marks the final answer against the moves from Start to the head (FR-061).
     * Correct: the attempt is {@link AttemptStatus#VERIFIED_FINISHED} at
     * {@code now}, the server time, and accepts no more actions. Wrong: the
     * incorrect-final-submission count goes up (FR-083) and the player keeps
     * solving (FR-069). Either way the revision goes up and a receipt is kept,
     * so a retry is never counted twice. A malformed answer changes nothing.
     */
    public FinalAnswerReply submitFinalAnswer(SubmitFinalAnswer command, FinalAnswerChecker checker, Instant now) {
        if (checker == null || now == null) {
            throw new IllegalArgumentException("Final answer checker and time must not be null");
        }
        return execute(command, FinalAnswerReply.class, () -> {
            requireHead(command.expectedHead());
            Optional<FinalAnswerFailure> failure = checker.check(network, history.activeMoves(), command.answer());
            if (failure.isEmpty()) {
                status = AttemptStatus.VERIFIED_FINISHED;
                finishedAt = Optional.of(now);
            } else {
                incorrectFinalSubmissions++;
            }
            revision++;
            return new FinalAnswerReply(revision, status, failure);
        });
    }

    /** A history action: its rule returns the new history (or throws), and the reply shows the new position. */
    private AttemptReply change(AttemptCommand command, UnaryOperator<AttemptHistory> rule) {
        return execute(command, AttemptReply.class, () -> {
            history = rule.apply(history);
            revision++;
            return new AttemptReply(revision, history.head(), history.headSnapshot());
        });
    }

    /**
     * The same steps for every action. (1) A retried action gets its earlier
     * reply; this comes first, so a retry after a lost reply still works once
     * the revision has moved on or the attempt has finished. (2) Only a solving
     * attempt accepts actions. (3) The client must have seen the current
     * revision. (4) The action applies its own rule and commits, moving the
     * revision on; a rule that throws leaves everything unchanged. (5) The
     * reply is kept as a receipt. Rejected actions are not recorded, so a retry
     * of one is evaluated again.
     */
    private <R extends AttemptResult> R execute(AttemptCommand command, Class<R> replyType, Supplier<R> action) {
        if (command == null) {
            throw new IllegalArgumentException("Command must not be null");
        }
        Optional<AttemptResult> earlier = receipts.replay(command);
        if (earlier.isPresent()) {
            // An equal command is the same kind of action, so its reply is the same kind.
            return replyType.cast(earlier.get());
        }
        if (status != AttemptStatus.SOLVING) {
            throw new AttemptNotSolvingException();
        }
        if (command.expectedRevision() != revision) {
            throw new StaleAttemptException();
        }
        R reply = action.get();
        receipts.record(command, reply);
        return reply;
    }

    private void requireHead(Optional<StepId> expectedHead) {
        if (!expectedHead.equals(history.head())) {
            throw new StaleAttemptException();
        }
    }

    public long revision() {
        return revision;
    }

    public AttemptStatus status() {
        return status;
    }

    public int incorrectFinalSubmissions() {
        return incorrectFinalSubmissions;
    }

    /** The server time of the verified final answer; empty until then. */
    public Optional<Instant> finishedAt() {
        return finishedAt;
    }

    public GameMode mode() {
        return mode;
    }

    public Optional<StepId> head() {
        return history.head();
    }

    public Optional<StepId> tail() {
        return history.tail();
    }

    public PlayerSnapshot currentSnapshot() {
        return history.headSnapshot();
    }

    public List<HistoryEntry> visibleHistory() {
        return history.visibleHistory();
    }

    public Collection<AugmentationStep> allSteps() {
        return history.allSteps();
    }
}
