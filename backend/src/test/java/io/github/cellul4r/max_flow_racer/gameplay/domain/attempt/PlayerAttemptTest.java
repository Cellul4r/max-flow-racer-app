package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.ClientActionId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.MoveToStep;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RedoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RestartAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitFinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.UndoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.HistoryActionRejectedException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.HistoryEntry;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswerChecker;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswerFailure;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.InvalidFinalAnswerException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdit;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.ChallengeMoveValidation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.MoveValidation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided.GuidedMoveValidation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided.IncorrectMoveException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.InvalidMoveException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.MoveStructureChecker;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

/**
 * The attempt aggregate: revisions, retries, stale clients, modes, and the
 * history actions from GAMEPLAY-CORE US2 and US4. Network: S=1, 2, 3, T=4
 * from {@code GameplayFixtures}.
 */
class PlayerAttemptTest {
    private final MoveValidation challenge = new ChallengeMoveValidation(new MoveStructureChecker());
    private final MoveValidation guided = new GuidedMoveValidation(new MoveStructureChecker());
    private final PlayerAttempt attempt = PlayerAttempt.start(network(), GameMode.CHALLENGE);
    private final FinalAnswerChecker checker = new FinalAnswerChecker(
            new GuidedMoveValidation(new MoveStructureChecker()));

    private static final Instant NOW = Instant.parse("2026-12-02T10:15:30Z");
    // {S} with S->2 and S->3 is a minimum cut of the fixture network; its maximum flow is 5.
    private static final FinalAnswer RIGHT = new FinalAnswer(5, Set.of(S), Set.of(new EdgeId(1), new EdgeId(2)));
    private static final FinalAnswer WRONG_FLOW = new FinalAnswer(4, Set.of(S), Set.of(new EdgeId(1), new EdgeId(2)));

    // Well-formed Challenge moves with different typed values, so their snapshots differ.
    private static final AugmentationMove A = move(List.of(forward(1), forward(4)), new ResidualEdit(forward(1), 2));
    private static final AugmentationMove B = move(List.of(forward(2), forward(5)), new ResidualEdit(forward(2), 1));
    private static final AugmentationMove C = move(List.of(forward(1), forward(4)), new ResidualEdit(backward(1), 99));
    private static final AugmentationMove D = move(List.of(forward(2), forward(5)), new ResidualEdit(forward(5), 0));

    // ---- US2: Undo, Redo, branching ----

    @Test
    void everyAcceptedChangeAdvancesTheRevisionAndUndoRestoresTheExactEarlierSnapshot() {
        submit(A);
        AttemptReply afterB = submit(B);
        AttemptReply afterC = submit(C);
        assertEquals(3, afterC.revision());

        AttemptReply undone = attempt.undo(new UndoAugmentation(newId(), 3));
        assertEquals(4, undone.revision(), "Undo moves the revision forward, never back");
        assertEquals(afterB.head(), undone.head());
        assertEquals(afterB.snapshot(), undone.snapshot());

        AttemptReply redone = attempt.redo(new RedoAugmentation(newId(), 4));
        assertEquals(5, redone.revision());
        assertEquals(afterC.snapshot(), redone.snapshot());
        assertEquals(99, redone.snapshot().capacityOf(backward(1)), "a wrong Challenge value comes back exactly");

        assertRejectedWithoutChange(() -> attempt.redo(new RedoAugmentation(newId(), 5)), "Nothing to redo.");
    }

    @Test
    void undoTwiceThenRedoTwiceReturnsToTheSameMove() {
        submit(A);
        submit(B);
        AttemptReply afterC = submit(C);
        attempt.undo(new UndoAugmentation(newId(), 3));
        attempt.undo(new UndoAugmentation(newId(), 4));
        attempt.redo(new RedoAugmentation(newId(), 5));
        AttemptReply back = attempt.redo(new RedoAugmentation(newId(), 6));

        assertEquals(afterC.head(), back.head());
        assertEquals(afterC.snapshot(), back.snapshot());
    }

    @Test
    void aNewMoveAfterUndoBranchesAndTheUndoneMoveNeverReturns() {
        submit(A);
        submit(B);
        submit(C);
        attempt.undo(new UndoAugmentation(newId(), 3));
        submit(D);

        assertEquals(List.of(new StepId(1), new StepId(2), new StepId(4)), visibleSteps());
        assertRejectedWithoutChange(() -> attempt.redo(new RedoAugmentation(newId(), 5)), "Nothing to redo.");
        assertRejectedWithoutChange(() -> attempt.moveTo(new MoveToStep(newId(), 5, Optional.of(new StepId(3)))),
                "That move is not in your history.");
    }

    @Test
    void undoWithNothingToUndoIsRejected() {
        assertRejectedWithoutChange(() -> attempt.undo(new UndoAugmentation(newId(), 0)), "Nothing to undo.");
    }

    // ---- US4: move to any listed step ----

    @Test
    void movesBackSeveralStepsAndForwardAgainWithOneRevisionEach() {
        AttemptReply afterA = submit(A);
        submit(B);
        submit(C);
        AttemptReply afterD = submit(D);

        AttemptReply atA = attempt.moveTo(new MoveToStep(newId(), 4, afterA.head()));
        assertEquals(5, atA.revision());
        assertEquals(afterA.snapshot(), atA.snapshot());
        assertEquals(List.of(false, true, true, true), undoneFlags());

        AttemptReply atD = attempt.moveTo(new MoveToStep(newId(), 5, afterD.head()));
        assertEquals(6, atD.revision());
        assertEquals(afterD.snapshot(), atD.snapshot());
    }

    @Test
    void movingToStartShowsTheOriginalGraphAndKeepsRedo() {
        submit(A);
        AttemptReply atStart = attempt.moveTo(new MoveToStep(newId(), 1, Optional.empty()));

        assertEquals(Optional.empty(), atStart.head());
        assertEquals(PlayerSnapshot.initial(network()), atStart.snapshot());
        assertEquals(Optional.of(new StepId(1)), attempt.redo(new RedoAugmentation(newId(), 2)).head());
    }

    @Test
    void movingToTheCurrentOrAnUnknownStepIsRejected() {
        AttemptReply afterA = submit(A);

        assertRejectedWithoutChange(() -> attempt.moveTo(new MoveToStep(newId(), 1, afterA.head())),
                "You are already at that move.");
        assertRejectedWithoutChange(() -> attempt.moveTo(new MoveToStep(newId(), 1, Optional.of(new StepId(7)))),
                "That move is not in your history.");
    }

    @Test
    void historyRowsShowOnlyWhatThePlayerEntered() {
        submit(A);
        submit(B);
        attempt.undo(new UndoAugmentation(newId(), 2));

        assertEquals(List.of(
                new HistoryEntry(1, new StepId(1), A, true, false),
                new HistoryEntry(2, new StepId(2), B, false, true)), attempt.visibleHistory());
    }

    // ---- Restart ----

    @Test
    void restartInChallengeModeReturnsToTheOriginalGraphAndClearsRedo() {
        submit(A);
        submit(B);
        attempt.undo(new UndoAugmentation(newId(), 2));

        AttemptReply restarted = attempt.restart(new RestartAttempt(newId(), 3));

        assertEquals(4, restarted.revision());
        assertEquals(Optional.empty(), restarted.head());
        assertEquals(PlayerSnapshot.initial(network()), restarted.snapshot());
        assertEquals(List.of(), attempt.visibleHistory());
        assertRejectedWithoutChange(() -> attempt.redo(new RedoAugmentation(newId(), 4)), "Nothing to redo.");
    }

    @Test
    void restartInGuidedModeIsRejected() {
        PlayerAttempt guidedAttempt = PlayerAttempt.start(network(), GameMode.GUIDED);
        guidedAttempt.submit(new SubmitAugmentation(newId(), 0, Optional.empty(), rightFirstMove()), guided);

        var failure = assertThrows(HistoryActionRejectedException.class,
                () -> guidedAttempt.restart(new RestartAttempt(newId(), 1)));
        assertEquals("Restart is only available in Challenge Mode.", failure.getMessage());
        assertEquals(1, guidedAttempt.revision());
    }

    // ---- stale clients ----

    @Test
    void aStaleRevisionIsRejectedAndChangesNothing() {
        submit(A);

        var failure = assertThrows(StaleAttemptException.class,
                () -> attempt.undo(new UndoAugmentation(newId(), 0)));
        assertEquals("Your game has changed. Reload to continue.", failure.getMessage());
        assertEquals(1, attempt.revision());
        assertEquals(Optional.of(new StepId(1)), attempt.head());
    }

    @Test
    void aMoveFromAStaleHeadIsRejectedAndChangesNothing() {
        submit(A);
        attempt.undo(new UndoAugmentation(newId(), 1));

        // Revision 2 is current, but this tab still thinks it is at step 1.
        assertThrows(StaleAttemptException.class, () -> attempt.submit(
                new SubmitAugmentation(newId(), 2, Optional.of(new StepId(1)), B), challenge));
        assertEquals(2, attempt.revision());
        assertEquals(1, attempt.allSteps().size());
    }

    // ---- retries (idempotency) ----

    @Test
    void aRetriedActionGetsTheSameReplyWithoutASecondStep() {
        SubmitAugmentation command = new SubmitAugmentation(newId(), 0, Optional.empty(), A);
        AttemptReply first = attempt.submit(command, challenge);
        submit(B);   // the state moves on after the lost reply

        AttemptReply retried = attempt.submit(command, challenge);

        assertEquals(first, retried);
        assertEquals(2, attempt.revision());
        assertEquals(2, attempt.allSteps().size());
    }

    @Test
    void reusingAnActionIdForADifferentActionIsRejected() {
        ClientActionId id = newId();
        attempt.submit(new SubmitAugmentation(id, 0, Optional.empty(), A), challenge);

        assertThrows(ClientActionIdReusedException.class, () -> attempt.undo(new UndoAugmentation(id, 1)));
        assertEquals(1, attempt.revision());
    }

    @Test
    void recognisesOnlyAnActionItAccepted() {
        UndoAugmentation rejectedUndo = new UndoAugmentation(newId(), 0);
        assertThrows(HistoryActionRejectedException.class, () -> attempt.undo(rejectedUndo));
        SubmitAugmentation accepted = new SubmitAugmentation(newId(), 0, Optional.empty(), A);
        attempt.submit(accepted, challenge);

        assertTrue(attempt.hasAccepted(accepted));
        assertFalse(attempt.hasAccepted(rejectedUndo), "a rejected action keeps no receipt");
        assertFalse(attempt.hasAccepted(new UndoAugmentation(newId(), 1)), "a new action is not a retry");
        assertFalse(attempt.hasAccepted(new SubmitAugmentation(accepted.clientActionId(), 0, Optional.empty(), B)),
                "the same action ID with a different command is not a retry");
    }

    // ---- validation per mode ----

    @Test
    void aWrongMoveInGuidedModeChangesNothing() {
        PlayerAttempt guidedAttempt = PlayerAttempt.start(network(), GameMode.GUIDED);
        AugmentationMove wrongBottleneck = new AugmentationMove(List.of(forward(1), forward(4)), 3, List.of());

        assertThrows(IncorrectMoveException.class, () -> guidedAttempt.submit(
                new SubmitAugmentation(newId(), 0, Optional.empty(), wrongBottleneck), guided));
        assertEquals(0, guidedAttempt.revision());
        assertEquals(Optional.empty(), guidedAttempt.head());
        assertEquals(List.of(), List.copyOf(guidedAttempt.allSteps()));
    }

    @Test
    void aMalformedMoveChangesNothingInEitherMode() {
        AugmentationMove malformed = new AugmentationMove(List.of(forward(1), forward(3)), 1, List.of());

        assertThrows(InvalidMoveException.class, () -> attempt.submit(
                new SubmitAugmentation(newId(), 0, Optional.empty(), malformed), challenge));
        assertEquals(0, attempt.revision());
    }

    @Test
    void aWrongMoveInChallengeModeIsSavedExactlyAsTyped() {
        AttemptReply saved = submit(C);

        assertEquals(1, saved.revision());
        assertEquals(99, saved.snapshot().capacityOf(backward(1)));
        assertEquals(saved.snapshot(), attempt.currentSnapshot());
    }

    @Test
    void undoAndRedoWorkInGuidedModeToo() {
        PlayerAttempt guidedAttempt = PlayerAttempt.start(network(), GameMode.GUIDED);
        AttemptReply first = guidedAttempt.submit(
                new SubmitAugmentation(newId(), 0, Optional.empty(), rightFirstMove()), guided);

        assertEquals(Optional.empty(), guidedAttempt.undo(new UndoAugmentation(newId(), 1)).head());
        assertEquals(first.snapshot(), guidedAttempt.redo(new RedoAugmentation(newId(), 2)).snapshot());
    }

    // ---- US3: the final answer ----

    @Test
    void aCorrectFinalAnswerFinishesTheAttemptAtTheServerTime() {
        solve();

        FinalAnswerReply reply = finalAnswer(RIGHT);

        assertEquals(new FinalAnswerReply(4, AttemptStatus.VERIFIED_FINISHED, Optional.empty()), reply);
        assertEquals(AttemptStatus.VERIFIED_FINISHED, attempt.status());
        assertEquals(Optional.of(NOW), attempt.finishedAt());
        assertEquals(0, attempt.incorrectFinalSubmissions());
    }

    @Test
    void aFinishedAttemptRejectsEveryNewAction() {
        solve();
        finalAnswer(RIGHT);

        assertAll(
                () -> assertFinished(() -> submit(A)),
                () -> assertFinished(() -> attempt.undo(new UndoAugmentation(newId(), 4))),
                () -> assertFinished(() -> attempt.redo(new RedoAugmentation(newId(), 4))),
                () -> assertFinished(() -> attempt.moveTo(new MoveToStep(newId(), 4, Optional.empty()))),
                () -> assertFinished(() -> attempt.restart(new RestartAttempt(newId(), 4))),
                () -> assertFinished(() -> finalAnswer(RIGHT)));
        assertEquals(4, attempt.revision());
    }

    @Test
    void aRetryOfTheWinningSubmissionGetsTheSameReply() {
        solve();
        SubmitFinalAnswer command = new SubmitFinalAnswer(newId(), 3, attempt.head(), RIGHT);
        FinalAnswerReply first = attempt.submitFinalAnswer(command, checker, NOW);

        FinalAnswerReply retried = attempt.submitFinalAnswer(command, checker, NOW.plusSeconds(5));

        assertEquals(first, retried);
        assertEquals(Optional.of(NOW), attempt.finishedAt(), "the retry does not move the finish time");
    }

    @Test
    void aWrongFinalAnswerIsCountedAndNamesOnlyTheFirstFailingPart() {
        solve();

        FinalAnswerReply reply = finalAnswer(WRONG_FLOW);

        assertEquals(new FinalAnswerReply(4, AttemptStatus.SOLVING, Optional.of(FinalAnswerFailure.FLOW)), reply);
        assertEquals(1, attempt.incorrectFinalSubmissions());
        assertEquals(Optional.empty(), attempt.finishedAt());
    }

    @Test
    void afterAWrongFinalAnswerThePlayerKeepsPlayingAndCanStillFinish() {
        solve();
        finalAnswer(WRONG_FLOW);

        attempt.undo(new UndoAugmentation(newId(), 4));
        attempt.redo(new RedoAugmentation(newId(), 5));
        FinalAnswerReply reply = finalAnswer(RIGHT);

        assertEquals(AttemptStatus.VERIFIED_FINISHED, reply.status());
        assertEquals(7, reply.revision());
        assertEquals(1, attempt.incorrectFinalSubmissions(), "the earlier wrong answer still counts");
    }

    @Test
    void aRetriedWrongAnswerIsNotCountedTwice() {
        solve();
        SubmitFinalAnswer command = new SubmitFinalAnswer(newId(), 3, attempt.head(), WRONG_FLOW);
        FinalAnswerReply first = attempt.submitFinalAnswer(command, checker, NOW);

        assertEquals(first, attempt.submitFinalAnswer(command, checker, NOW));
        assertEquals(1, attempt.incorrectFinalSubmissions());
        assertEquals(4, attempt.revision());
    }

    @Test
    void restartKeepsTheIncorrectFinalSubmissionCount() {
        solve();
        finalAnswer(WRONG_FLOW);

        attempt.restart(new RestartAttempt(newId(), 4));

        assertEquals(1, attempt.incorrectFinalSubmissions());
        assertEquals(Optional.of(FinalAnswerFailure.FLOW), finalAnswer(RIGHT).failure(), "nothing is solved yet");
        assertEquals(2, attempt.incorrectFinalSubmissions());
    }

    @Test
    void aStaleFinalAnswerChangesNothingAndIsNotCounted() {
        solve();

        assertThrows(StaleAttemptException.class, () -> attempt.submitFinalAnswer(
                new SubmitFinalAnswer(newId(), 2, attempt.head(), RIGHT), checker, NOW));
        assertThrows(StaleAttemptException.class, () -> attempt.submitFinalAnswer(
                new SubmitFinalAnswer(newId(), 3, Optional.of(new StepId(2)), RIGHT), checker, NOW));
        assertEquals(3, attempt.revision());
        assertEquals(AttemptStatus.SOLVING, attempt.status());
        assertEquals(0, attempt.incorrectFinalSubmissions());
    }

    @Test
    void aMalformedFinalAnswerChangesNothingAndIsNotCounted() {
        solve();

        assertThrows(InvalidFinalAnswerException.class,
                () -> finalAnswer(new FinalAnswer(5, Set.of(S, new NodeId(9)), Set.of())));
        assertEquals(3, attempt.revision());
        assertEquals(0, attempt.incorrectFinalSubmissions());
    }

    @Test
    void onlyTheActiveLineIsMarked() {
        solve();
        submit(C);   // a wrong Challenge move after the solution...
        attempt.undo(new UndoAugmentation(newId(), 4));   // ...that is undone, so it is not on the active line

        assertEquals(AttemptStatus.VERIFIED_FINISHED, finalAnswer(RIGHT).status());
    }

    @Test
    void aWrongChallengeMoveOnTheActiveLineFailsTheMoves() {
        submit(C);
        for (AugmentationMove move : solution()) {
            submit(move);
        }

        assertEquals(Optional.of(FinalAnswerFailure.MOVES), finalAnswer(RIGHT).failure());
    }

    @Test
    void guidedModeFinishesTheSameWay() {
        PlayerAttempt guidedAttempt = PlayerAttempt.start(network(), GameMode.GUIDED);
        for (AugmentationMove move : solution()) {
            guidedAttempt.submit(new SubmitAugmentation(newId(), guidedAttempt.revision(), guidedAttempt.head(),
                    move), guided);
        }

        FinalAnswerReply reply = guidedAttempt.submitFinalAnswer(
                new SubmitFinalAnswer(newId(), 3, guidedAttempt.head(), RIGHT), checker, NOW);

        assertEquals(AttemptStatus.VERIFIED_FINISHED, reply.status());
    }

    @Test
    void rejectsMissingInput() {
        SubmitFinalAnswer finalCommand = new SubmitFinalAnswer(newId(), 0, Optional.empty(), RIGHT);
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> PlayerAttempt.start(null, GameMode.GUIDED)),
                () -> assertThrows(IllegalArgumentException.class, () -> PlayerAttempt.start(network(), null)),
                () -> assertThrows(IllegalArgumentException.class, () -> attempt.undo(null)),
                () -> assertThrows(IllegalArgumentException.class, () -> attempt.submit(
                        new SubmitAugmentation(newId(), 0, Optional.empty(), A), null)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> attempt.submitFinalAnswer(finalCommand, null, NOW)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> attempt.submitFinalAnswer(finalCommand, checker, null)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> attempt.submitFinalAnswer(null, checker, NOW)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new SubmitFinalAnswer(newId(), 0, null, RIGHT)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new SubmitFinalAnswer(newId(), 0, Optional.empty(), null)));
        assertEquals(AttemptStatus.SOLVING, attempt.status());
        assertEquals(0, attempt.revision());
    }

    // ---- helpers ----

    /** Submits the three exactly right moves (revisions 1 to 3); the head is step 3. */
    private void solve() {
        for (AugmentationMove move : solution()) {
            submit(move);
        }
    }

    private FinalAnswerReply finalAnswer(FinalAnswer answer) {
        return attempt.submitFinalAnswer(
                new SubmitFinalAnswer(newId(), attempt.revision(), attempt.head(), answer), checker, NOW);
    }

    private static void assertFinished(Executable action) {
        var failure = assertThrows(AttemptNotSolvingException.class, action);
        assertEquals("This attempt is finished.", failure.getMessage());
    }

    private AttemptReply submit(AugmentationMove move) {
        return attempt.submit(new SubmitAugmentation(newId(), attempt.revision(), attempt.head(), move), challenge);
    }

    private void assertRejectedWithoutChange(Executable action, String message) {
        long revision = attempt.revision();
        Optional<StepId> head = attempt.head();
        var failure = assertThrows(HistoryActionRejectedException.class, action);
        assertEquals(message, failure.getMessage());
        assertEquals(revision, attempt.revision());
        assertEquals(head, attempt.head());
    }

    private List<StepId> visibleSteps() {
        return attempt.visibleHistory().stream().map(HistoryEntry::step).toList();
    }

    private List<Boolean> undoneFlags() {
        return attempt.visibleHistory().stream().map(HistoryEntry::undone).toList();
    }

    private static ClientActionId newId() {
        return new ClientActionId(UUID.randomUUID());
    }

    private static AugmentationMove move(List<ResidualEdgeId> path, ResidualEdit edit) {
        return new AugmentationMove(path, 1, List.of(edit));
    }

    /** The exactly right first move S->2->T with bottleneck 2, accepted in Guided Mode. */
    private static AugmentationMove rightFirstMove() {
        return new AugmentationMove(List.of(forward(1), forward(4)), 2, List.of(
                new ResidualEdit(forward(1), 1), new ResidualEdit(backward(1), 2),
                new ResidualEdit(forward(4), 0), new ResidualEdit(backward(4), 2)));
    }
}
