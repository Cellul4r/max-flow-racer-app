package io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.entity;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.AttemptCommand;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.MoveToStep;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RedoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RestartAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitFinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.UndoAugmentation;

/** attempt_commands.command_type: which of the six player actions a row records. */
public enum CommandType {
    SUBMIT_AUGMENTATION,
    UNDO,
    REDO,
    MOVE_TO_STEP,
    RESTART,
    SUBMIT_FINAL_ANSWER;

    /** A switch over the sealed command types, so a seventh action does not compile until it has a type here. */
    public static CommandType of(AttemptCommand command) {
        return switch (command) {
            case SubmitAugmentation submit -> SUBMIT_AUGMENTATION;
            case UndoAugmentation undo -> UNDO;
            case RedoAugmentation redo -> REDO;
            case MoveToStep moveTo -> MOVE_TO_STEP;
            case RestartAttempt restart -> RESTART;
            case SubmitFinalAnswer answer -> SUBMIT_FINAL_ANSWER;
        };
    }
}
