package io.github.cellul4r.max_flow_racer.gameplay.application;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.MoveValidations;

/**
 * Submits one augmentation (GAMEPLAY-CORE US1), checked by the round's mode:
 * Guided Mode saves only an exactly right move and explains a wrong one;
 * Challenge Mode saves any well-formed move as typed, with no hint (FR-075).
 * The presentation adapter supplies the participant and round IDs.
 */
public final class SubmitAugmentationUseCase {
    private final AttemptActionRunner actions;
    private final MoveValidations validations;

    public SubmitAugmentationUseCase(AttemptActionRunner actions, MoveValidations validations) {
        if (actions == null || validations == null) {
            throw new IllegalArgumentException("Submit augmentation dependencies must not be null");
        }
        this.actions = actions;
        this.validations = validations;
    }

    public AttemptReply execute(long participantId, long roundId, SubmitAugmentation command) {
        return actions.run(participantId, roundId, command,
                (attempt, now) -> attempt.submit(command, validations.forMode(attempt.mode())));
    }
}
