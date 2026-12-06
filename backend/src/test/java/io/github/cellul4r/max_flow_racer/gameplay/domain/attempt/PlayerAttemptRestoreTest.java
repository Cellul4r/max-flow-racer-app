package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.AttemptCommand;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.ClientActionId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.MoveToStep;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RedoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RestartAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitFinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.UndoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswerChecker;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdit;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.ChallengeMoveValidation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.MoveValidation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.MoveValidations;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided.GuidedMoveValidation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.MoveStructureChecker;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.Edge;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

/**
 * Rebuilding a saved attempt (LS-3b): what the attempt gives out to be saved,
 * and that a restored copy behaves exactly like the original. Network: S=1,
 * 2, 3, T=4 from {@code GameplayFixtures}.
 */
class PlayerAttemptRestoreTest {
    private static final MoveValidation CHALLENGE = new ChallengeMoveValidation(new MoveStructureChecker());
    private static final MoveValidations VALIDATIONS = new MoveValidations(Map.of(
            GameMode.GUIDED, new GuidedMoveValidation(new MoveStructureChecker()),
            GameMode.CHALLENGE, CHALLENGE));
    private static final FinalAnswerChecker CHECKER =
            new FinalAnswerChecker(new GuidedMoveValidation(new MoveStructureChecker()));
    private static final Instant NOW = Instant.parse("2026-12-06T10:15:30Z");
    private static final FinalAnswer WRONG_FLOW = new FinalAnswer(4, Set.of(S), Set.of(new EdgeId(1), new EdgeId(2)));
    private static final FinalAnswer RIGHT = new FinalAnswer(5, Set.of(S), Set.of(new EdgeId(1), new EdgeId(2)));
    // Well-formed Challenge moves with different typed values; C types a wrong 99.
    private static final AugmentationMove A = move(List.of(forward(1), forward(4)), new ResidualEdit(forward(1), 2));
    private static final AugmentationMove B = move(List.of(forward(2), forward(5)), new ResidualEdit(forward(2), 1));
    private static final AugmentationMove C = move(List.of(forward(1), forward(4)), new ResidualEdit(backward(1), 99));
    private static final AugmentationMove D = move(List.of(forward(2), forward(5)), new ResidualEdit(forward(5), 0));

    /** A played attempt and how it got there, named for the test report. */
    record Played(GameMode mode, Consumer<PlayerAttempt> actions) {
        PlayerAttempt play() {
            PlayerAttempt attempt = PlayerAttempt.start(network(), mode);
            actions.accept(attempt);
            return attempt;
        }
    }

    static Stream<Named<Played>> shapes() {
        return Stream.of(
                Named.of("Start only", new Played(GameMode.CHALLENGE, attempt -> { })),
                Named.of("a straight line with a wrong Challenge value",
                        new Played(GameMode.CHALLENGE, attempt -> submitAll(attempt, A, B, C))),
                Named.of("undone steps", new Played(GameMode.CHALLENGE, attempt -> {
                    submitAll(attempt, A, B, C);
                    attempt.undo(new UndoAugmentation(newId(), attempt.revision()));
                    attempt.undo(new UndoAugmentation(newId(), attempt.revision()));
                })),
                Named.of("an abandoned branch", new Played(GameMode.CHALLENGE, attempt -> {
                    submitAll(attempt, A, B);
                    attempt.undo(new UndoAugmentation(newId(), attempt.revision()));
                    submitAll(attempt, C);
                })),
                Named.of("redone after moving to Start", new Played(GameMode.CHALLENGE, attempt -> {
                    submitAll(attempt, A, B);
                    attempt.moveTo(new MoveToStep(newId(), attempt.revision(), Optional.empty()));
                    attempt.redo(new RedoAugmentation(newId(), attempt.revision()));
                })),
                Named.of("after Restart", new Played(GameMode.CHALLENGE, attempt -> {
                    submitAll(attempt, A, B);
                    attempt.restart(new RestartAttempt(newId(), attempt.revision()));
                })),
                Named.of("one wrong final answer", new Played(GameMode.GUIDED, attempt -> {
                    submitAll(attempt, solution().toArray(AugmentationMove[]::new));
                    finalAnswer(attempt, WRONG_FLOW);
                })),
                Named.of("verified finished", new Played(GameMode.GUIDED, attempt -> {
                    submitAll(attempt, solution().toArray(AugmentationMove[]::new));
                    finalAnswer(attempt, WRONG_FLOW);
                    finalAnswer(attempt, RIGHT);
                })));
    }

    @ParameterizedTest
    @MethodSource("shapes")
    void aRestoredAttemptHasTheSameState(Played played) {
        PlayerAttempt original = played.play();

        PlayerAttempt restored = RestoredCopy.of(original, network());

        assertAll(
                () -> assertEquals(original.mode(), restored.mode()),
                () -> assertEquals(original.revision(), restored.revision()),
                () -> assertEquals(original.status(), restored.status()),
                () -> assertEquals(original.incorrectFinalSubmissions(), restored.incorrectFinalSubmissions()),
                () -> assertEquals(original.finishedAt(), restored.finishedAt()),
                () -> assertEquals(original.head(), restored.head()),
                () -> assertEquals(original.tail(), restored.tail()),
                () -> assertEquals(original.currentSnapshot(), restored.currentSnapshot()),
                () -> assertEquals(original.visibleHistory(), restored.visibleHistory()),
                () -> assertEquals(List.copyOf(original.allSteps()), List.copyOf(restored.allSteps())),
                () -> assertEquals(original.receipts(), restored.receipts()));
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

    /** Sends any command to the attempt, the way the matching use case does. */
    private static AttemptResult perform(PlayerAttempt attempt, AttemptCommand command) {
        return switch (command) {
            case SubmitAugmentation submit -> attempt.submit(submit, VALIDATIONS.forMode(attempt.mode()));
            case UndoAugmentation undo -> attempt.undo(undo);
            case RedoAugmentation redo -> attempt.redo(redo);
            case MoveToStep moveTo -> attempt.moveTo(moveTo);
            case RestartAttempt restart -> attempt.restart(restart);
            case SubmitFinalAnswer answer -> attempt.submitFinalAnswer(answer, CHECKER, NOW);
        };
    }

    /** The reply, or the rejection's type and message, so both kinds of outcome can be compared. */
    private static Object outcome(PlayerAttempt attempt, AttemptCommand command) {
        try {
            return perform(attempt, command);
        } catch (RuntimeException rejected) {
            return rejected.getClass().getSimpleName() + ": " + rejected.getMessage();
        }
    }

    private static void submitAll(PlayerAttempt attempt, AugmentationMove... moves) {
        for (AugmentationMove move : moves) {
            perform(attempt, new SubmitAugmentation(newId(), attempt.revision(), attempt.head(), move));
        }
    }

    private static void finalAnswer(PlayerAttempt attempt, FinalAnswer answer) {
        perform(attempt, new SubmitFinalAnswer(newId(), attempt.revision(), attempt.head(), answer));
    }

    private static AugmentationMove move(List<ResidualEdgeId> path, ResidualEdit edit) {
        return new AugmentationMove(path, 1, List.of(edit));
    }

    private static ClientActionId newId() {
        return new ClientActionId(UUID.randomUUID());
    }
}
