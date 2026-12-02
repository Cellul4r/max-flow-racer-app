package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.AttemptCommand;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.MoveToStep;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RedoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RestartAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.UndoAugmentation;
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
 * <p>The mode's {@link MoveValidation} is passed to {@link #submit} rather than
 * stored, so the attempt stays plain state plus rules and the use case decides
 * which validation fits the round. The transitions to a finished status and the
 * incorrect-final-submission count come with the final answer (GP-4).
 */
public final class PlayerAttempt {
    private final FlowNetwork network;
    private final GameMode mode;
    private final CommandReceipts receipts = new CommandReceipts();
    private AttemptHistory history;
    private long revision;
    private AttemptStatus status = AttemptStatus.SOLVING;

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
        return execute(command, current -> {
            if (!command.expectedHead().equals(current.head())) {
                throw new StaleAttemptException();
            }
            validation.validate(network, current.headSnapshot(), command.move());
            return current.append(command.move());
        });
    }

    public AttemptReply undo(UndoAugmentation command) {
        return execute(command, AttemptHistory::undo);
    }

    public AttemptReply redo(RedoAugmentation command) {
        return execute(command, AttemptHistory::redo);
    }

    public AttemptReply moveTo(MoveToStep command) {
        return execute(command, current -> current.moveTo(command.target()));
    }

    public AttemptReply restart(RestartAttempt command) {
        return execute(command, current -> {
            if (mode != GameMode.CHALLENGE) {
                throw new HistoryActionRejectedException("Restart is only available in Challenge Mode.");
            }
            return current.restart();
        });
    }

    /**
     * The same steps for every action. (1) A retried action gets its earlier
     * reply; this comes first, so a retry after a lost reply still works once
     * the revision has moved on. (2) Only a solving attempt accepts actions.
     * (3) The client must have seen the current revision. (4) The action's own
     * rule changes the history or throws, leaving everything unchanged.
     * (5) Commit: new history, next revision, receipt. Rejected actions are not
     * recorded, so a retry of one is evaluated again.
     */
    private AttemptReply execute(AttemptCommand command, UnaryOperator<AttemptHistory> change) {
        if (command == null) {
            throw new IllegalArgumentException("Command must not be null");
        }
        Optional<AttemptReply> earlier = receipts.replay(command);
        if (earlier.isPresent()) {
            return earlier.get();
        }
        if (status != AttemptStatus.SOLVING) {
            throw new AttemptNotSolvingException();
        }
        if (command.expectedRevision() != revision) {
            throw new StaleAttemptException();
        }
        history = change.apply(history);
        revision++;
        AttemptReply reply = new AttemptReply(revision, history.head(), history.headSnapshot());
        receipts.record(command, reply);
        return reply;
    }

    public long revision() {
        return revision;
    }

    public AttemptStatus status() {
        return status;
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
