package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.ClientActionId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitFinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.UndoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswerFailure;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;

/** One accepted action and the reply it got, as a saved command row gives it back. */
class CommandReceiptTest {
    private static final ClientActionId ID = new ClientActionId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
    private static final UndoAugmentation UNDO = new UndoAugmentation(ID, 1);
    private static final SubmitFinalAnswer ANSWER = new SubmitFinalAnswer(ID, 0, Optional.empty(),
            new FinalAnswer(4, Set.of(S), Set.of()));
    private static final AttemptReply MOVE_REPLY = new AttemptReply(2, Optional.empty(), PlayerSnapshot.initial(network()));
    private static final FinalAnswerReply VERDICT = new FinalAnswerReply(1, AttemptStatus.SOLVING,
            Optional.of(FinalAnswerFailure.FLOW));

    @Test
    void pairsAnActionWithItsReply() {
        var receipt = new CommandReceipt(UNDO, MOVE_REPLY);

        assertEquals(UNDO, receipt.command());
        assertEquals(MOVE_REPLY, receipt.reply());
        assertEquals(new CommandReceipt(ANSWER, VERDICT), new CommandReceipt(ANSWER, VERDICT));
    }

    @Test
    void rejectsAReplyOfTheWrongKind() {
        assertThrows(IllegalArgumentException.class, () -> new CommandReceipt(ANSWER, MOVE_REPLY));
        assertThrows(IllegalArgumentException.class, () -> new CommandReceipt(UNDO, VERDICT));
    }

    @Test
    void rejectsMissingParts() {
        assertThrows(IllegalArgumentException.class, () -> new CommandReceipt(null, MOVE_REPLY));
        assertThrows(IllegalArgumentException.class, () -> new CommandReceipt(UNDO, null));
    }
}
