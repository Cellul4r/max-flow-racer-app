package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.backward;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.forward;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.network;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.S;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.solution;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.junit.jupiter.api.Named;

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
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

/**
 * Every attempt shape a player can reach, played on {@code GameplayFixtures}'
 * network, and the tools to play them: shared by the restore tests (LS-3b)
 * and the database tests (LS-3e), so both check the same shapes.
 */
public final class PlayedAttempts {
    public static final MoveValidation CHALLENGE = new ChallengeMoveValidation(new MoveStructureChecker());
    public static final MoveValidations VALIDATIONS = new MoveValidations(Map.of(
            GameMode.GUIDED, new GuidedMoveValidation(new MoveStructureChecker()),
            GameMode.CHALLENGE, CHALLENGE));
    public static final FinalAnswerChecker CHECKER =
            new FinalAnswerChecker(new GuidedMoveValidation(new MoveStructureChecker()));
    public static final Instant NOW = Instant.parse("2026-12-06T10:15:30Z");
    public static final FinalAnswer WRONG_FLOW = new FinalAnswer(4, Set.of(S), Set.of(new EdgeId(1), new EdgeId(2)));
    public static final FinalAnswer RIGHT = new FinalAnswer(5, Set.of(S), Set.of(new EdgeId(1), new EdgeId(2)));
    // Well-formed Challenge moves with different typed values; C types a wrong 99.
    public static final AugmentationMove A = move(List.of(forward(1), forward(4)), new ResidualEdit(forward(1), 2));
    public static final AugmentationMove B = move(List.of(forward(2), forward(5)), new ResidualEdit(forward(2), 1));
    public static final AugmentationMove C = move(List.of(forward(1), forward(4)), new ResidualEdit(backward(1), 99));
    public static final AugmentationMove D = move(List.of(forward(2), forward(5)), new ResidualEdit(forward(5), 0));

    private PlayedAttempts() {
    }

    /** A played attempt and how it got there, named for the test report. */
    public record Played(GameMode mode, Consumer<PlayerAttempt> actions) {
        public PlayerAttempt play() {
            PlayerAttempt attempt = PlayerAttempt.start(network(), mode);
            actions.accept(attempt);
            return attempt;
        }
    }

    public static Stream<Named<Played>> shapes() {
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

    /** Everything a player or a retry can see is the same in both attempts. */
    public static void assertSameState(PlayerAttempt expected, PlayerAttempt actual) {
        assertAll(
                () -> assertEquals(expected.mode(), actual.mode()),
                () -> assertEquals(expected.revision(), actual.revision()),
                () -> assertEquals(expected.status(), actual.status()),
                () -> assertEquals(expected.incorrectFinalSubmissions(), actual.incorrectFinalSubmissions()),
                () -> assertEquals(expected.finishedAt(), actual.finishedAt()),
                () -> assertEquals(expected.head(), actual.head()),
                () -> assertEquals(expected.tail(), actual.tail()),
                () -> assertEquals(expected.currentSnapshot(), actual.currentSnapshot()),
                () -> assertEquals(expected.visibleHistory(), actual.visibleHistory()),
                () -> assertEquals(List.copyOf(expected.allSteps()), List.copyOf(actual.allSteps())),
                () -> assertEquals(expected.receipts(), actual.receipts()));
    }

    /** Sends any command to the attempt, the way the matching use case does. */
    public static AttemptResult perform(PlayerAttempt attempt, AttemptCommand command) {
        return switch (command) {
            case SubmitAugmentation submit -> attempt.submit(submit, VALIDATIONS.forMode(attempt.mode()));
            case UndoAugmentation undo -> attempt.undo(undo);
            case RedoAugmentation redo -> attempt.redo(redo);
            case MoveToStep moveTo -> attempt.moveTo(moveTo);
            case RestartAttempt restart -> attempt.restart(restart);
            case SubmitFinalAnswer answer -> attempt.submitFinalAnswer(answer, CHECKER, NOW);
        };
    }

    public static void submitAll(PlayerAttempt attempt, AugmentationMove... moves) {
        for (AugmentationMove move : moves) {
            perform(attempt, new SubmitAugmentation(newId(), attempt.revision(), attempt.head(), move));
        }
    }

    public static void finalAnswer(PlayerAttempt attempt, FinalAnswer answer) {
        perform(attempt, new SubmitFinalAnswer(newId(), attempt.revision(), attempt.head(), answer));
    }

    public static ClientActionId newId() {
        return new ClientActionId(UUID.randomUUID());
    }

    private static AugmentationMove move(List<ResidualEdgeId> path, ResidualEdit edit) {
        return new AugmentationMove(path, 1, List.of(edit));
    }
}
