package io.github.cellul4r.max_flow_racer.gameplay.application;

import static io.github.cellul4r.max_flow_racer.gameplay.application.AttemptUseCaseFixtures.*;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.UndoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.HistoryActionRejectedException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;

/** GAMEPLAY-CORE US2: Undo goes back one move, keeps Redo, and is saved like any other change. */
class UndoAugmentationUseCaseTest {
    private final InMemoryPlayerAttemptRepository attempts = new InMemoryPlayerAttemptRepository();
    private final UndoAugmentationUseCase useCase = new UndoAugmentationUseCase(runner(attempts));

    @Test
    void restoresTheExactSnapshotOfThePreviousMoveAndSavesIt() {
        PlayerAttempt attempt = store(played(GameMode.CHALLENGE, A, B, C));

        AttemptReply reply = useCase.execute(PARTICIPANT, ROUND, new UndoAugmentation(newId(), 3));

        assertEquals(4, reply.revision(), "Undo moves the revision forward, never back");
        assertEquals(Optional.of(new StepId(2)), reply.head());
        assertEquals(2, reply.snapshot().capacityOf(forward(1)), "A's typed value");
        assertEquals(1, reply.snapshot().capacityOf(forward(2)), "B's typed value");
        assertEquals(0, reply.snapshot().capacityOf(backward(1)), "C's 99 is undone");
        assertEquals(Optional.of(new StepId(3)), attempt.tail(), "the tail is kept, so Redo still works");
        assertEquals(4, attempts.storedRevision(KEY));
        assertEquals(1, attempts.saves());
    }

    @Test
    void worksTheSameInGuidedMode() {
        store(played(GameMode.GUIDED, solution().get(0)));

        AttemptReply reply = useCase.execute(PARTICIPANT, ROUND, new UndoAugmentation(newId(), 1));

        assertEquals(Optional.empty(), reply.head());
        assertEquals(PlayerSnapshot.initial(network()), reply.snapshot());
        assertEquals(2, attempts.storedRevision(KEY));
    }

    @Test
    void rejectsUndoAtStartAndSavesNothing() {
        store(played(GameMode.CHALLENGE));

        var exception = assertThrows(HistoryActionRejectedException.class,
                () -> useCase.execute(PARTICIPANT, ROUND, new UndoAugmentation(newId(), 0)));

        assertEquals("Nothing to undo.", exception.getMessage());
        assertEquals(0, attempts.storedRevision(KEY));
        assertEquals(0, attempts.saves());
    }

    @Test
    void rejectsUndoBeforeThePlayersFirstMoveAndSavesNothing() {
        var firstAction = new UndoAugmentationUseCase(runner(attempts, roundIn(GameMode.CHALLENGE)));

        var exception = assertThrows(HistoryActionRejectedException.class,
                () -> firstAction.execute(PARTICIPANT, ROUND, new UndoAugmentation(newId(), 0)));

        assertEquals("Nothing to undo.", exception.getMessage());
        assertEquals(Optional.empty(), attempts.stored(KEY), "nothing to act on, so nothing is saved");
        assertEquals(0, attempts.saves());
    }

    @Test
    void rejectsAMissingRunner() {
        assertThrows(IllegalArgumentException.class, () -> new UndoAugmentationUseCase(null));
    }

    private PlayerAttempt store(PlayerAttempt attempt) {
        attempts.add(KEY, attempt);
        return attempt;
    }
}
