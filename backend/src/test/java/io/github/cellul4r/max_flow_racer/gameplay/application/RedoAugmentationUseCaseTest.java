package io.github.cellul4r.max_flow_racer.gameplay.application;

import static io.github.cellul4r.max_flow_racer.gameplay.application.AttemptUseCaseFixtures.*;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RedoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.UndoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.HistoryActionRejectedException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;

/** GAMEPLAY-CORE US2: Redo brings back the next undone move exactly as the player typed it. */
class RedoAugmentationUseCaseTest {
    private final InMemoryPlayerAttemptRepository attempts = new InMemoryPlayerAttemptRepository();
    private final RedoAugmentationUseCase useCase = new RedoAugmentationUseCase(runner(attempts));

    @Test
    void restoresTheUndoneMoveExactlyAsTypedAndSavesIt() {
        PlayerAttempt attempt = played(GameMode.CHALLENGE, A, B, C);
        attempt.undo(new UndoAugmentation(newId(), 3));
        attempts.add(KEY, attempt);

        AttemptReply reply = useCase.execute(PARTICIPANT, ROUND, new RedoAugmentation(newId(), 4));

        assertEquals(5, reply.revision());
        assertEquals(Optional.of(new StepId(3)), reply.head());
        assertEquals(99, reply.snapshot().capacityOf(backward(1)), "a wrong Challenge value comes back exactly");
        assertEquals(5, attempts.storedRevision(KEY));
        assertEquals(1, attempts.saves());
    }

    @Test
    void rejectsRedoWithNothingUndoneAndSavesNothing() {
        attempts.add(KEY, played(GameMode.CHALLENGE, A));

        var exception = assertThrows(HistoryActionRejectedException.class,
                () -> useCase.execute(PARTICIPANT, ROUND, new RedoAugmentation(newId(), 1)));

        assertEquals("Nothing to redo.", exception.getMessage());
        assertEquals(1, attempts.storedRevision(KEY));
        assertEquals(0, attempts.saves());
    }

    @Test
    void rejectsRedoBeforeThePlayersFirstMoveAndSavesNothing() {
        var firstAction = new RedoAugmentationUseCase(runner(attempts, roundIn(GameMode.CHALLENGE)));

        var exception = assertThrows(HistoryActionRejectedException.class,
                () -> firstAction.execute(PARTICIPANT, ROUND, new RedoAugmentation(newId(), 0)));

        assertEquals("Nothing to redo.", exception.getMessage());
        assertEquals(Optional.empty(), attempts.stored(KEY), "nothing to act on, so nothing is saved");
        assertEquals(0, attempts.saves());
    }

    @Test
    void rejectsAMissingRunner() {
        assertThrows(IllegalArgumentException.class, () -> new RedoAugmentationUseCase(null));
    }
}
