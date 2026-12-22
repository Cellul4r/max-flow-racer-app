package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayedAttempts.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.AttemptCommand;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RestartAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitFinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.UndoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.AttemptHistory;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.Edge;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

/**
 * Rebuilding a saved attempt (LS-3b): what the attempt gives out to be saved,
 * and that a restored copy behaves exactly like the original. Network: S=1,
 * 2, 3, T=4 from {@code GameplayFixtures}; shapes and moves from
 * {@link PlayedAttempts}.
 */
class PlayerAttemptRestoreTest {

    /** The shapes are shared with the database tests, so both check the same attempts. */
    static Stream<Named<Played>> shapes() {
        return PlayedAttempts.shapes();
    }

    @ParameterizedTest
    @MethodSource("shapes")
    void aRestoredAttemptHasTheSameState(Played played) {
        PlayerAttempt original = played.play();

        PlayerAttempt restored = RestoredCopy.of(original, network());

        assertSameState(original, restored);
    }

    @ParameterizedTest
    @MethodSource("shapes")
    void everyEarlierActionRetriedOnTheRestoredAttemptGetsItsEarlierReply(Played played) {
        PlayerAttempt original = played.play();
        PlayerAttempt restored = RestoredCopy.of(original, network());

        for (CommandReceipt receipt : original.receipts()) {
            assertEquals(receipt.reply(), perform(restored, receipt.command()));
        }
        assertEquals(original.revision(), restored.revision(), "retries change nothing");
    }

    @ParameterizedTest
    @MethodSource("shapes")
    void anActionIdReusedForADifferentActionIsStillRefused(Played played) {
        PlayerAttempt original = played.play();
        PlayerAttempt restored = RestoredCopy.of(original, network());

        for (CommandReceipt receipt : original.receipts()) {
            var different = new RestartAttempt(receipt.command().clientActionId(), restored.revision() + 100);
            assertThrows(ClientActionIdReusedException.class, () -> restored.restart(different));
        }
    }

    @ParameterizedTest
    @MethodSource("shapes")
    void theNextActionHasTheSameOutcomeOnTheRestoredAttempt(Played played) {
        PlayerAttempt original = played.play();
        PlayerAttempt restored = RestoredCopy.of(original, network());
        var next = new SubmitAugmentation(newId(), original.revision(), original.head(), D);

        // A reply in Challenge Mode; a rejection in Guided Mode (D is wrong there) or once finished.
        assertEquals(outcome(original, next), outcome(restored, next));
        assertEquals(original.revision(), restored.revision());
        assertEquals(original.visibleHistory(), restored.visibleHistory());
    }

    @Test
    void listsItsReceiptsInTheOrderTheActionsWereAccepted() {
        PlayerAttempt attempt = PlayerAttempt.start(network(), GameMode.CHALLENGE);
        var submit = new SubmitAugmentation(newId(), 0, Optional.empty(), A);
        AttemptReply submitted = attempt.submit(submit, CHALLENGE);
        var undo = new UndoAugmentation(newId(), 1);
        AttemptReply undone = attempt.undo(undo);
        var answer = new SubmitFinalAnswer(newId(), 2, Optional.empty(), WRONG_FLOW);
        FinalAnswerReply verdict = attempt.submitFinalAnswer(answer, CHECKER, NOW);

        assertEquals(List.of(new CommandReceipt(submit, submitted), new CommandReceipt(undo, undone),
                new CommandReceipt(answer, verdict)), attempt.receipts());
        assertThrows(UnsupportedOperationException.class, () -> attempt.receipts().clear());
    }

    // ---- damaged saved data is refused, not loaded ----

    /** A Challenge attempt after A then B (revision 2), saved as its parts, for the refusal tests. */
    private record Parts(AttemptHistory history, AttemptProgress progress, List<CommandReceipt> receipts) {
        static Parts saved() {
            PlayerAttempt attempt = PlayerAttempt.start(network(), GameMode.CHALLENGE);
            submitAll(attempt, A, B);
            AttemptHistory history = AttemptHistory.restore(network(), RestoredCopy.savedSteps(attempt),
                    attempt.head(), attempt.tail());
            var progress = new AttemptProgress(attempt.revision(), attempt.status(), 0, Optional.empty());
            return new Parts(history, progress, attempt.receipts());
        }

        PlayerAttempt restore() {
            return PlayerAttempt.restore(network(), GameMode.CHALLENGE, history, progress, receipts);
        }

        Parts withReceipts(List<CommandReceipt> changed) {
            return new Parts(history, progress, changed);
        }

        CommandReceipt first() {
            return receipts.get(0);
        }
    }

    @Test
    void theRefusalTestsStartFromPartsThatRestore() {
        assertEquals(2, Parts.saved().restore().revision());
    }

    @Test
    void refusesAHistoryFromAnotherProblem() {
        Parts parts = Parts.saved();
        AttemptHistory otherProblem = AttemptHistory.start(
                new FlowNetwork(List.of(S, T), List.of(new Edge(new EdgeId(1), S, T, 4)), S, T));

        var failure = assertThrows(IllegalArgumentException.class, () -> PlayerAttempt.restore(network(),
                GameMode.CHALLENGE, otherProblem, parts.progress(), List.of()));

        assertTrue(failure.getMessage().contains("another problem"), failure.getMessage());
    }

    @Test
    void refusesAReceiptFromAfterTheAttemptsRevision() {
        Parts parts = Parts.saved();
        var tooLate = new CommandReceipt(new UndoAugmentation(newId(), 2),
                new AttemptReply(3, Optional.of(new StepId(1)), parts.history().snapshotAt(Optional.of(new StepId(1)))));

        assertRefused(parts.withReceipts(append(parts.receipts(), tooLate)), "revision 3");
    }

    @Test
    void refusesTwoReceiptsWithTheSameRevision() {
        Parts parts = Parts.saved();
        CommandReceipt first = parts.first();
        var sameRevision = new CommandReceipt(new UndoAugmentation(newId(), 0), first.reply());

        assertRefused(parts.withReceipts(append(parts.receipts(), sameRevision)), "revision 1");
    }

    @Test
    void refusesTwoReceiptsWithTheSameActionId() {
        Parts parts = Parts.saved();
        CommandReceipt first = parts.first();
        var sameId = new CommandReceipt(new UndoAugmentation(first.command().clientActionId(), 2),
                new AttemptReply(3, Optional.of(new StepId(1)), parts.history().snapshotAt(Optional.of(new StepId(1)))));
        var progress = new AttemptProgress(3, AttemptStatus.SOLVING, 0, Optional.empty());

        var failure = assertThrows(IllegalArgumentException.class, () -> PlayerAttempt.restore(network(),
                GameMode.CHALLENGE, parts.history(), progress, append(parts.receipts(), sameId)));

        assertTrue(failure.getMessage().contains("action ID"), failure.getMessage());
    }

    @Test
    void refusesAMoveReplyWhoseHeadIsNotAStoredStep() {
        Parts parts = Parts.saved();
        CommandReceipt first = parts.first();
        var unknownHead = new CommandReceipt(first.command(),
                new AttemptReply(1, Optional.of(new StepId(9)), parts.history().snapshotAt(Optional.empty())));

        assertRefused(parts.withReceipts(List.of(unknownHead, parts.receipts().get(1))), "step 9");
    }

    @Test
    void refusesAMoveReplyWhoseSnapshotIsNotItsStepsSnapshot() {
        Parts parts = Parts.saved();
        CommandReceipt first = parts.first();
        var wrongSnapshot = new CommandReceipt(first.command(),
                new AttemptReply(1, Optional.of(new StepId(1)), parts.history().snapshotAt(Optional.empty())));

        assertRefused(parts.withReceipts(List.of(wrongSnapshot, parts.receipts().get(1))), "snapshot");
    }

    @Test
    void rejectsMissingParts() {
        Parts parts = Parts.saved();
        AttemptHistory history = parts.history();
        AttemptProgress progress = parts.progress();
        List<CommandReceipt> receipts = parts.receipts();

        assertAll(
                () -> assertThrows(IllegalArgumentException.class,
                        () -> PlayerAttempt.restore(null, GameMode.CHALLENGE, history, progress, receipts)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> PlayerAttempt.restore(network(), null, history, progress, receipts)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> PlayerAttempt.restore(network(), GameMode.CHALLENGE, null, progress, receipts)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> PlayerAttempt.restore(network(), GameMode.CHALLENGE, history, null, receipts)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> PlayerAttempt.restore(network(), GameMode.CHALLENGE, history, progress, null)));
    }

    private static void assertRefused(Parts parts, String messagePart) {
        var failure = assertThrows(IllegalArgumentException.class, parts::restore);
        assertTrue(failure.getMessage().contains(messagePart), failure.getMessage());
    }

    private static List<CommandReceipt> append(List<CommandReceipt> receipts, CommandReceipt extra) {
        return Stream.concat(receipts.stream(), Stream.of(extra)).toList();
    }

    /** The reply, or the rejection's type and message, so both kinds of outcome can be compared. */
    private static Object outcome(PlayerAttempt attempt, AttemptCommand command) {
        try {
            return perform(attempt, command);
        } catch (RuntimeException rejected) {
            return rejected.getClass().getSimpleName() + ": " + rejected.getMessage();
        }
    }
}
