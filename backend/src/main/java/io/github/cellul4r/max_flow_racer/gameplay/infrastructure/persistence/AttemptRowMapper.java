package io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptProgress;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptResult;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.CommandReceipt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.FinalAnswerReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.AttemptCommand;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.ClientActionId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.MoveToStep;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RedoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RestartAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitFinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.UndoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.AttemptHistory;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.AugmentationStep;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.SavedStep;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.AttemptJson.FinalAnswerPayload;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.entity.AttemptCommandEntity;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.entity.AugmentationStepEntity;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.entity.CommandType;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.entity.PlayerAttemptEntity;

/**
 * Maps between the attempt's parts and its rows, storing each fact once
 * (LS-3c): a step row keeps the move as typed, without its snapshot; a
 * command row keeps only what its other rows do not (a Submit's move is its
 * step row, found by the same action ID, and its expected head is that step's
 * parent); a move reply keeps its head, and its snapshot comes back from the
 * history. Rows no real attempt can have fail with an exception here or in
 * the domain's restore factories.
 */
final class AttemptRowMapper {
    private AttemptRowMapper() {
    }

    static AugmentationStepEntity stepRow(long attemptId, AugmentationStep step, ClientActionId madeBy) {
        AugmentationMove move = step.move();
        return new AugmentationStepEntity(attemptId, step.id().value(), number(step.parent()), madeBy.value(),
                AttemptJson.writePath(move.path()), move.bottleneck(), AttemptJson.writeEdits(move.edits()));
    }

    static SavedStep savedStep(AugmentationStepEntity row) {
        return new SavedStep(new StepId(row.getStepNumber()), step(row.getParentStepNumber()),
                new AugmentationMove(AttemptJson.readPath(row.getPath()), row.getBottleneck(),
                        AttemptJson.readEdits(row.getEdits())));
    }

    static AttemptCommandEntity commandRow(long attemptId, CommandReceipt receipt, Instant acceptedAt) {
        AttemptCommand command = receipt.command();
        String payload = switch (command) {
            case MoveToStep moveTo -> AttemptJson.writeMoveTarget(moveTo.target());
            case SubmitFinalAnswer answer -> AttemptJson.writeFinalAnswer(answer.expectedHead(), answer.answer());
            default -> null;
        };
        long expected = command.expectedRevision();
        UUID id = command.clientActionId().value();
        CommandType type = CommandType.of(command);
        return switch (receipt.reply()) {
            case AttemptReply reply -> new AttemptCommandEntity(attemptId, id, type, expected, reply.revision(),
                    payload, number(reply.head()), null, null, acceptedAt);
            case FinalAnswerReply verdict -> new AttemptCommandEntity(attemptId, id, type, expected,
                    verdict.revision(), payload, null, verdict.status(), verdict.failure().orElse(null), acceptedAt);
        };
    }

    /**
     * Rebuilds a receipt from its row. {@code stepsByAction} gives each step
     * by the action that made it; {@code history} gives a move reply's
     * snapshot.
     */
    static CommandReceipt receipt(AttemptCommandEntity row, Map<UUID, SavedStep> stepsByAction,
            AttemptHistory history) {
        var id = new ClientActionId(row.getClientActionId());
        long expected = row.getExpectedRevision();
        AttemptCommand command = switch (row.getCommandType()) {
            case SUBMIT_AUGMENTATION -> {
                SavedStep step = stepsByAction.get(row.getClientActionId());
                if (step == null) {
                    throw new IllegalStateException("Submit " + row.getClientActionId() + " has no step");
                }
                yield new SubmitAugmentation(id, expected, step.parent(), step.move());
            }
            case UNDO -> new UndoAugmentation(id, expected);
            case REDO -> new RedoAugmentation(id, expected);
            case RESTART -> new RestartAttempt(id, expected);
            case MOVE_TO_STEP -> new MoveToStep(id, expected, AttemptJson.readMoveTarget(row.getCommandPayload()));
            case SUBMIT_FINAL_ANSWER -> {
                FinalAnswerPayload payload = AttemptJson.readFinalAnswer(row.getCommandPayload());
                yield new SubmitFinalAnswer(id, expected, payload.expectedHead(), payload.answer());
            }
        };
        return new CommandReceipt(command, reply(row, history));
    }

    static AttemptProgress progress(PlayerAttemptEntity row) {
        return new AttemptProgress(row.getAttemptRevision(), row.getStatus(), row.getIncorrectFinalSubmissions(),
                Optional.ofNullable(row.getVerifiedFinishedAt()));
    }

    /** A step number column: null = Start. */
    static Optional<StepId> step(Integer number) {
        return Optional.ofNullable(number).map(StepId::new);
    }

    static Integer number(Optional<StepId> step) {
        return step.map(StepId::value).orElse(null);
    }

    private static AttemptResult reply(AttemptCommandEntity row, AttemptHistory history) {
        if (row.getCommandType() == CommandType.SUBMIT_FINAL_ANSWER) {
            return new FinalAnswerReply(row.getResultingRevision(), row.getFinalStatus(),
                    Optional.ofNullable(row.getFailedPart()));
        }
        Optional<StepId> head = step(row.getReplyHeadStepNumber());
        return new AttemptReply(row.getResultingRevision(), head, history.snapshotAt(head));
    }
}
