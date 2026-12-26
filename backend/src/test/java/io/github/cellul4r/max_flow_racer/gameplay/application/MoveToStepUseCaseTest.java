package io.github.cellul4r.max_flow_racer.gameplay.application;

import static io.github.cellul4r.max_flow_racer.gameplay.application.AttemptUseCaseFixtures.*;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.MoveToStep;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.HistoryActionRejectedException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;

/** GAMEPLAY-CORE US4: continue from any listed move, several steps back at once, keeping Redo. */
class MoveToStepUseCaseTest {
    private final InMemoryPlayerAttemptRepository attempts = new InMemoryPlayerAttemptRepository();
    private final MoveToStepUseCase useCase = new MoveToStepUseCase(runner(attempts));

    @Test
    void goesBackSeveralMovesInOneSavedRevision() {
        PlayerAttempt attempt = store(played(GameMode.CHALLENGE, A, B, C, D));

        AttemptReply reply = useCase.execute(PARTICIPANT, ROUND,
                new MoveToStep(newId(), 4, Optional.of(new StepId(1))));

        assertEquals(5, reply.revision());
        assertEquals(Optional.of(new StepId(1)), reply.head());
        assertEquals(2, reply.snapshot().capacityOf(forward(1)), "A's typed value");
        assertEquals(2, reply.snapshot().capacityOf(forward(2)), "B is not applied yet");
        assertEquals(Optional.of(new StepId(4)), attempt.tail(), "B, C, and D stay undone and can be redone");
        assertEquals(5, attempts.storedRevision(KEY));
        assertEquals(1, attempts.saves());
    }

    @Test
    void movingToStartShowsTheOriginalGraphAndKeepsRedo() {
        PlayerAttempt attempt = store(played(GameMode.CHALLENGE, A));

        AttemptReply reply = useCase.execute(PARTICIPANT, ROUND, new MoveToStep(newId(), 1, Optional.empty()));

        assertEquals(Optional.empty(), reply.head());
        assertEquals(PlayerSnapshot.initial(network()), reply.snapshot());
        assertEquals(Optional.of(new StepId(1)), attempt.tail());
        assertEquals(2, attempts.storedRevision(KEY));
    }

    @ParameterizedTest
    @CsvSource({
            "1, You are already at that move.",
            "9, That move is not in your history." })
    void rejectsTheCurrentMoveOrAnUnknownOneAndSavesNothing(int target, String message) {
        store(played(GameMode.CHALLENGE, A));

        var exception = assertThrows(HistoryActionRejectedException.class, () -> useCase.execute(PARTICIPANT,
                ROUND, new MoveToStep(newId(), 1, Optional.of(new StepId(target)))));

        assertEquals(message, exception.getMessage());
        assertEquals(1, attempts.storedRevision(KEY));
        assertEquals(0, attempts.saves());
    }

    @ParameterizedTest
    @CsvSource({
            "0, You are already at that move.",
            "1, That move is not in your history." })
    void rejectsMovingBeforeThePlayersFirstMoveAndSavesNothing(int target, String message) {
        var firstAction = new MoveToStepUseCase(runner(attempts, roundIn(GameMode.CHALLENGE)));
        Optional<StepId> to = target == 0 ? Optional.empty() : Optional.of(new StepId(target));

        var exception = assertThrows(HistoryActionRejectedException.class,
                () -> firstAction.execute(PARTICIPANT, ROUND, new MoveToStep(newId(), 0, to)));

        assertEquals(message, exception.getMessage());
        assertEquals(Optional.empty(), attempts.stored(KEY), "nothing to act on, so nothing is saved");
        assertEquals(0, attempts.saves());
    }

    @Test
    void rejectsAMissingRunner() {
        assertThrows(IllegalArgumentException.class, () -> new MoveToStepUseCase(null));
    }

    private PlayerAttempt store(PlayerAttempt attempt) {
        attempts.add(KEY, attempt);
        return attempt;
    }
}
