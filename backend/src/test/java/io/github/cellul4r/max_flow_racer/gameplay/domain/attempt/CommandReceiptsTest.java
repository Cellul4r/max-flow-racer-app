package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.ClientActionId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RedoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitFinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.UndoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswerFailure;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;

class CommandReceiptsTest {
    private final CommandReceipts receipts = new CommandReceipts();
    private final ClientActionId id = new ClientActionId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
    private final AttemptReply reply = new AttemptReply(1, Optional.of(new StepId(1)), PlayerSnapshot.initial(network()));

    @Test
    void anUnseenActionHasNoEarlierReply() {
        assertEquals(Optional.empty(), receipts.replay(new UndoAugmentation(id, 0)));
    }

    @Test
    void theSameActionAgainGetsTheEarlierReply() {
        receipts.record(new UndoAugmentation(id, 0), reply);

        assertEquals(Optional.of(reply), receipts.replay(new UndoAugmentation(id, 0)));
    }

    @Test
    void aFinalAnswerGetsItsEarlierVerdictBack() {
        SubmitFinalAnswer command = new SubmitFinalAnswer(id, 3, Optional.empty(),
                new FinalAnswer(4, Set.of(S), Set.of()));
        FinalAnswerReply verdict = new FinalAnswerReply(4, AttemptStatus.SOLVING,
                Optional.of(FinalAnswerFailure.FLOW));
        receipts.record(command, verdict);

        assertEquals(Optional.of(verdict), receipts.replay(command));
    }

    @Test
    void reusingAnActionIdForADifferentCommandIsRejected() {
        receipts.record(new UndoAugmentation(id, 0), reply);

        var failure = assertThrows(ClientActionIdReusedException.class,
                () -> receipts.replay(new RedoAugmentation(id, 0)));
        assertEquals("Something went wrong. Reload to continue.", failure.getMessage());
        assertThrows(ClientActionIdReusedException.class, () -> receipts.replay(new UndoAugmentation(id, 1)));
    }

    @Test
    void knowsWhichCommandsItAccepted() {
        receipts.record(new UndoAugmentation(id, 0), reply);

        assertTrue(receipts.accepted(new UndoAugmentation(id, 0)));
        assertFalse(receipts.accepted(new UndoAugmentation(
                new ClientActionId(UUID.fromString("00000000-0000-0000-0000-000000000002")), 0)));
        assertFalse(receipts.accepted(new RedoAugmentation(id, 0)), "a reused ID is not a retry, and does not throw");
    }

    @Test
    void rejectsMissingInput() {
        assertThrows(IllegalArgumentException.class, () -> receipts.replay(null));
        assertThrows(IllegalArgumentException.class, () -> receipts.accepted(null));
        assertThrows(IllegalArgumentException.class, () -> receipts.record(null, reply));
        assertThrows(IllegalArgumentException.class, () -> receipts.record(new UndoAugmentation(id, 0), null));
        assertThrows(IllegalArgumentException.class, () -> new ClientActionId(null));
    }
}
