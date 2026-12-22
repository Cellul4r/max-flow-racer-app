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
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RestartAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitFinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.HistoryActionRejectedException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;

/** GAMEPLAY-CORE US2: Restart, in Challenge Mode only, returns to the original graph and clears Redo. */
class RestartAttemptUseCaseTest {
    private final InMemoryPlayerAttemptRepository attempts = new InMemoryPlayerAttemptRepository();
    private final RestartAttemptUseCase useCase = new RestartAttemptUseCase(runner(attempts));

    @Test
    void returnsToTheOriginalGraphClearsRedoKeepsTheCountAndSaves() {
        PlayerAttempt attempt = played(GameMode.CHALLENGE, A, B);
        attempt.submitFinalAnswer(new SubmitFinalAnswer(newId(), 2, attempt.head(), WRONG_FLOW), CHECKER, NOW);
        attempts.add(KEY, attempt);

        AttemptReply reply = useCase.execute(PARTICIPANT, ROUND, new RestartAttempt(newId(), 3));

        assertEquals(4, reply.revision());
        assertEquals(Optional.empty(), reply.head());
        assertEquals(PlayerSnapshot.initial(network()), reply.snapshot());
        assertEquals(Optional.empty(), attempt.tail(), "Redo is cleared");
        assertEquals(1, attempt.incorrectFinalSubmissions(), "Restart refunds no penalty");
        assertEquals(4, attempts.storedRevision(KEY));
        assertEquals(1, attempts.saves());
    }

    @Test
    void rejectsRestartInGuidedModeAndSavesNothing() {
        attempts.add(KEY, played(GameMode.GUIDED, solution().get(0)));

        assertRejectedWithoutSaving(new RestartAttempt(newId(), 1), "Restart is only available in Challenge Mode.");
    }

    @Test
    void rejectsRestartAtStartAndSavesNothing() {
        attempts.add(KEY, played(GameMode.CHALLENGE));

        assertRejectedWithoutSaving(new RestartAttempt(newId(), 0), "Nothing to restart.");
    }

    @ParameterizedTest
    @CsvSource({
            "GUIDED, Restart is only available in Challenge Mode.",
            "CHALLENGE, Nothing to restart." })
    void rejectsRestartBeforeThePlayersFirstMoveAndSavesNothing(GameMode mode, String message) {
        var firstAction = new RestartAttemptUseCase(runner(attempts, roundIn(mode)));

        var exception = assertThrows(HistoryActionRejectedException.class,
                () -> firstAction.execute(PARTICIPANT, ROUND, new RestartAttempt(newId(), 0)));

        assertEquals(message, exception.getMessage());
        assertEquals(Optional.empty(), attempts.stored(KEY), "nothing to act on, so nothing is saved");
        assertEquals(0, attempts.saves());
    }

    @Test
    void rejectsAMissingRunner() {
        assertThrows(IllegalArgumentException.class, () -> new RestartAttemptUseCase(null));
    }

    private void assertRejectedWithoutSaving(RestartAttempt command, String message) {
        long before = attempts.storedRevision(KEY);

        var exception = assertThrows(HistoryActionRejectedException.class,
                () -> useCase.execute(PARTICIPANT, ROUND, command));

        assertEquals(message, exception.getMessage());
        assertEquals(before, attempts.storedRevision(KEY));
        assertEquals(0, attempts.saves());
    }
}
