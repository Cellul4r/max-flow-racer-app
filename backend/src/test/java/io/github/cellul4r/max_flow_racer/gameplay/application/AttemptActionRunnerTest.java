package io.github.cellul4r.max_flow_racer.gameplay.application;

import static io.github.cellul4r.max_flow_racer.gameplay.application.AttemptUseCaseFixtures.*;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.HistoryActionRejectedException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.StaleAttemptException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.UndoAugmentation;

/**
 * The steps every player action shares: find the participant's attempt, check
 * that the round is open, apply the action, and save only a change, from the
 * revision it was loaded at.
 */
class AttemptActionRunnerTest {
    private final InMemoryPlayerAttemptRepository attempts = new InMemoryPlayerAttemptRepository();
    private final FakeActiveRoundGateway rounds = new FakeActiveRoundGateway();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final AttemptActionRunner runner = new AttemptActionRunner(attempts, attempts, rounds, clock);

    /** Reads the attempt without changing it. */
    private static final BiFunction<PlayerAttempt, Instant, AttemptReply> LOOK =
            (attempt, now) -> new AttemptReply(attempt.revision(), attempt.head(), attempt.currentSnapshot());

    AttemptActionRunnerTest() {
        attempts.add(ATTEMPT, PARTICIPANT, PlayerAttempt.start(network(), GameMode.CHALLENGE));
    }

    @Test
    void savesAChangedAttemptFromTheRevisionItWasLoadedAt() {
        AttemptReply reply = runner.run(PARTICIPANT, ATTEMPT, (attempt, now) -> submit(attempt));

        assertEquals(1, reply.revision());
        assertEquals(1, attempts.storedRevision(ATTEMPT));
        assertEquals(1, attempts.saves());
    }

    @Test
    void doesNotSaveAnUnchangedAttempt() {
        AttemptReply reply = runner.run(PARTICIPANT, ATTEMPT, LOOK);

        assertEquals(0, reply.revision());
        assertEquals(0, attempts.saves());
    }

    @Test
    void reportsAStaleGameWhenAnotherRequestSavedFirst() {
        attempts.simulateConcurrentSave(ATTEMPT);

        var exception = assertThrows(StaleAttemptException.class,
                () -> runner.run(PARTICIPANT, ATTEMPT, (attempt, now) -> submit(attempt)));

        assertEquals("Your game has changed. Reload to continue.", exception.getMessage());
        assertEquals(1, attempts.storedRevision(ATTEMPT), "the other request's save is kept");
        assertEquals(0, attempts.saves());
    }

    @Test
    void givesTheRoundCheckAndTheActionTheServerTime() {
        List<Instant> actionTimes = new ArrayList<>();

        runner.run(PARTICIPANT, ATTEMPT, (attempt, now) -> {
            actionTimes.add(now);
            return LOOK.apply(attempt, now);
        });

        assertEquals(List.of(NOW), rounds.askedAt());
        assertEquals(List.of(NOW), actionTimes);
    }

    @Test
    void rejectsEveryActionOnceTheRoundIsClosed() {
        rounds.close();
        List<Instant> actionTimes = new ArrayList<>();

        var exception = assertThrows(RoundClosedException.class, () -> runner.run(PARTICIPANT, ATTEMPT,
                (attempt, now) -> {
                    actionTimes.add(now);
                    return submit(attempt);
                }));

        assertEquals("This round has ended.", exception.getMessage());
        assertEquals(List.of(), actionTimes, "the action never runs");
        assertEquals(0, attempts.storedRevision(ATTEMPT));
        assertEquals(0, attempts.saves());
    }

    @Test
    void hidesAnotherParticipantsAttemptLikeAMissingOne() {
        var otherOwner = assertThrows(AttemptNotFoundException.class,
                () -> runner.run(OTHER_PARTICIPANT, ATTEMPT, LOOK));
        var missing = assertThrows(AttemptNotFoundException.class,
                () -> runner.run(PARTICIPANT, 999, LOOK));

        assertEquals("We couldn't find your game.", otherOwner.getMessage());
        assertEquals(otherOwner.getMessage(), missing.getMessage());
        assertEquals(List.of(), rounds.askedAt(), "the round is not revealed for an attempt that is not yours");
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1, Long.MIN_VALUE })
    void rejectsNonPositiveIdsBeforeLookingAnythingUp(long invalidId) {
        var badParticipant = assertThrows(InvalidAttemptRequestException.class,
                () -> runner.run(invalidId, ATTEMPT, LOOK));
        var badAttempt = assertThrows(InvalidAttemptRequestException.class,
                () -> runner.run(PARTICIPANT, invalidId, LOOK));

        assertEquals("Participant ID must be positive", badParticipant.getMessage());
        assertEquals("Attempt ID must be positive", badAttempt.getMessage());
        assertEquals(0, attempts.loads());
        assertEquals(List.of(), rounds.askedAt());
    }

    @Test
    void anActionThatIsRejectedSavesNothing() {
        var exception = assertThrows(HistoryActionRejectedException.class, () -> runner.run(PARTICIPANT, ATTEMPT,
                (attempt, now) -> attempt.undo(new UndoAugmentation(newId(), 0))));

        assertEquals("Nothing to undo.", exception.getMessage());
        assertEquals(0, attempts.storedRevision(ATTEMPT));
        assertEquals(0, attempts.saves());
    }

    @Test
    void rejectsMissingDependenciesAndAMissingAction() {
        assertThrows(IllegalArgumentException.class, () -> new AttemptActionRunner(null, attempts, rounds, clock));
        assertThrows(IllegalArgumentException.class, () -> new AttemptActionRunner(attempts, null, rounds, clock));
        assertThrows(IllegalArgumentException.class, () -> new AttemptActionRunner(attempts, attempts, null, clock));
        assertThrows(IllegalArgumentException.class, () -> new AttemptActionRunner(attempts, attempts, rounds, null));
        assertThrows(IllegalArgumentException.class, () -> runner.<AttemptReply>run(PARTICIPANT, ATTEMPT, null));
    }

    private static AttemptReply submit(PlayerAttempt attempt) {
        return attempt.submit(new SubmitAugmentation(newId(), attempt.revision(), attempt.head(), C),
                VALIDATIONS.forMode(GameMode.CHALLENGE));
    }
}
