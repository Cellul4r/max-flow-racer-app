package io.github.cellul4r.max_flow_racer.gameplay.application;

import static io.github.cellul4r.max_flow_racer.gameplay.application.AttemptUseCaseFixtures.*;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.HistoryActionRejectedException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RestartAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitFinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswerChecker;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided.GuidedMoveValidation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.MoveStructureChecker;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;

/** GAMEPLAY-CORE US2: Restart, in Challenge Mode only, returns to the original graph and clears Redo. */
class RestartAttemptUseCaseTest {
    private final InMemoryPlayerAttemptRepository attempts = new InMemoryPlayerAttemptRepository();
    private final RestartAttemptUseCase useCase = new RestartAttemptUseCase(runner(attempts));

    @Test
    void returnsToTheOriginalGraphClearsRedoKeepsTheCountAndSaves() {
        PlayerAttempt attempt = played(GameMode.CHALLENGE, A, B);
        attempt.submitFinalAnswer(new SubmitFinalAnswer(newId(), 2, attempt.head(),
                new FinalAnswer(4, Set.of(S), Set.of(new EdgeId(1), new EdgeId(2)))),
                new FinalAnswerChecker(new GuidedMoveValidation(new MoveStructureChecker())), NOW);
        attempts.add(ATTEMPT, PARTICIPANT, attempt);

        AttemptReply reply = useCase.execute(PARTICIPANT, ATTEMPT, new RestartAttempt(newId(), 3));

        assertEquals(4, reply.revision());
        assertEquals(Optional.empty(), reply.head());
        assertEquals(PlayerSnapshot.initial(network()), reply.snapshot());
        assertEquals(Optional.empty(), attempt.tail(), "Redo is cleared");
        assertEquals(1, attempt.incorrectFinalSubmissions(), "Restart refunds no penalty");
        assertEquals(4, attempts.storedRevision(ATTEMPT));
        assertEquals(1, attempts.saves());
    }

    @Test
    void rejectsRestartInGuidedModeAndSavesNothing() {
        attempts.add(ATTEMPT, PARTICIPANT, played(GameMode.GUIDED, solution().get(0)));

        assertRejectedWithoutSaving(new RestartAttempt(newId(), 1), "Restart is only available in Challenge Mode.");
    }

    @Test
    void rejectsRestartAtStartAndSavesNothing() {
        attempts.add(ATTEMPT, PARTICIPANT, played(GameMode.CHALLENGE));

        assertRejectedWithoutSaving(new RestartAttempt(newId(), 0), "Nothing to restart.");
    }

    @Test
    void rejectsAMissingRunner() {
        assertThrows(IllegalArgumentException.class, () -> new RestartAttemptUseCase(null));
    }

    private void assertRejectedWithoutSaving(RestartAttempt command, String message) {
        long before = attempts.storedRevision(ATTEMPT);

        var exception = assertThrows(HistoryActionRejectedException.class,
                () -> useCase.execute(PARTICIPANT, ATTEMPT, command));

        assertEquals(message, exception.getMessage());
        assertEquals(before, attempts.storedRevision(ATTEMPT));
        assertEquals(0, attempts.saves());
    }
}
