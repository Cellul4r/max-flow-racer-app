package io.github.cellul4r.max_flow_racer.gameplay.application;

import static io.github.cellul4r.max_flow_racer.gameplay.application.AttemptUseCaseFixtures.*;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.application.FakeActiveRoundGateway.Question;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.AttemptNotFoundException;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.InvalidAttemptRequestException;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.RoundClosedException;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.AttemptKey;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundProblem;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.FinalAnswerReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.StaleAttemptException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitFinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.UndoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.HistoryActionRejectedException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;

/**
 * The steps every player action shares: find the player's attempt in the
 * round, check that the round is open (a retry of an accepted action gets its
 * saved reply even after it closed), apply the action, and save only a
 * change, from the revision it was loaded at.
 */
class AttemptActionRunnerTest {
    private static final AttemptKey OTHER_KEY = new AttemptKey(ROUND, OTHER_PARTICIPANT);

    private final InMemoryPlayerAttemptRepository attempts = new InMemoryPlayerAttemptRepository();
    private final InMemoryRoundProblems roundProblems = new InMemoryRoundProblems()
            .add(ROUND, new RoundProblem(network(), GameMode.CHALLENGE))
            .add(OTHER_ROUND, new RoundProblem(network(), GameMode.GUIDED));
    private final FakeActiveRoundGateway rounds = new FakeActiveRoundGateway();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final AttemptActionRunner runner =
            new AttemptActionRunner(attempts, attempts, roundProblems, rounds, clock);

    /**
     * A command the attempt has never accepted. The runner reads the command
     * only to let a retry through once the round has closed, so tests about
     * anything else pass this one.
     */
    private static final UndoAugmentation NEW_ACTION = new UndoAugmentation(newId(), 0);

    /** Reads the attempt without changing it. */
    private static final BiFunction<PlayerAttempt, Instant, AttemptReply> LOOK =
            (attempt, now) -> new AttemptReply(attempt.revision(), attempt.head(), attempt.currentSnapshot());

    AttemptActionRunnerTest() {
        attempts.add(KEY, PlayerAttempt.start(network(), GameMode.CHALLENGE));
    }

    @Test
    void savesAChangedAttemptFromTheRevisionItWasLoadedAt() {
        AttemptReply reply = runner.run(PARTICIPANT, ROUND, NEW_ACTION, (attempt, now) -> submit(attempt));

        assertEquals(1, reply.revision());
        assertEquals(1, attempts.storedRevision(KEY));
        assertEquals(1, attempts.saves());
    }

    @Test
    void startsAnAttemptFromTheRoundsProblemAndModeOnThePlayersFirstAction() {
        var firstKey = new AttemptKey(OTHER_ROUND, PARTICIPANT);

        AttemptReply reply = runner.run(PARTICIPANT, OTHER_ROUND, NEW_ACTION, (attempt, now) -> {
            assertEquals(GameMode.GUIDED, attempt.mode(), "the round's mode, not another round's");
            assertEquals(0, attempt.revision());
            return attempt.submit(new SubmitAugmentation(newId(), 0, attempt.head(), solution().get(0)),
                    VALIDATIONS.forMode(attempt.mode()));
        });

        assertEquals(1, reply.revision());
        assertEquals(1, attempts.storedRevision(firstKey), "inserted from revision 0");
        assertEquals(1, attempts.saves());
        assertEquals(1, roundProblems.lookups());
    }

    @Test
    void usesTheSavedAttemptWithoutLookingUpTheRoundsProblem() {
        PlayerAttempt saved = attempts.stored(KEY).orElseThrow();

        runner.run(PARTICIPANT, ROUND, NEW_ACTION, (attempt, now) -> {
            assertSame(saved, attempt);
            return LOOK.apply(attempt, now);
        });

        assertEquals(0, roundProblems.lookups());
    }

    @Test
    void answersNotFoundForARoundThatDoesNotExist() {
        long unknownRound = 999;

        var exception = assertThrows(AttemptNotFoundException.class,
                () -> runner.run(PARTICIPANT, unknownRound, NEW_ACTION, (attempt, now) -> submit(attempt)));

        assertEquals("We couldn't find your game.", exception.getMessage());
        assertEquals(List.of(), rounds.asked(), "an unknown round is not checked for being open");
        assertEquals(0, attempts.saves());
    }

    @Test
    void doesNotSaveAnUnchangedAttempt() {
        AttemptReply reply = runner.run(PARTICIPANT, ROUND, NEW_ACTION, LOOK);

        assertEquals(0, reply.revision());
        assertEquals(0, attempts.saves());
    }

    @Test
    void reportsAStaleGameWhenAnotherRequestSavedFirst() {
        attempts.simulateConcurrentSave(KEY);

        var exception = assertThrows(StaleAttemptException.class,
                () -> runner.run(PARTICIPANT, ROUND, NEW_ACTION, (attempt, now) -> submit(attempt)));

        assertEquals("Your game has changed. Reload to continue.", exception.getMessage());
        assertEquals(1, attempts.storedRevision(KEY), "the other request's save is kept");
        assertEquals(0, attempts.saves());
    }

    @Test
    void reportsAStaleGameWhenAnotherFirstActionStartedTheAttemptFirst() {
        PlayerAttempt winner = PlayerAttempt.start(network(), GameMode.CHALLENGE);
        submit(winner);

        var exception = assertThrows(StaleAttemptException.class, () -> runner.run(OTHER_PARTICIPANT, ROUND, NEW_ACTION,
                (attempt, now) -> {
                    // The other request inserts this player's attempt between our load and our save.
                    attempts.add(OTHER_KEY, winner);
                    return submit(attempt);
                }));

        assertEquals("Your game has changed. Reload to continue.", exception.getMessage());
        assertSame(winner, attempts.stored(OTHER_KEY).orElseThrow(), "the first insert is kept");
        assertEquals(1, attempts.storedRevision(OTHER_KEY));
        assertEquals(0, attempts.saves());
    }

    @Test
    void asksAboutTheRoundAndGivesTheActionTheServerTime() {
        List<Instant> actionTimes = new ArrayList<>();

        runner.run(PARTICIPANT, ROUND, NEW_ACTION, (attempt, now) -> {
            actionTimes.add(now);
            return LOOK.apply(attempt, now);
        });

        assertEquals(List.of(new Question(ROUND, NOW)), rounds.asked());
        assertEquals(List.of(NOW), actionTimes);
    }

    @Test
    void rejectsEveryActionOnceTheRoundIsClosed() {
        rounds.close();
        List<Instant> actionTimes = new ArrayList<>();

        var exception = assertThrows(RoundClosedException.class, () -> runner.run(PARTICIPANT, ROUND, NEW_ACTION,
                (attempt, now) -> {
                    actionTimes.add(now);
                    return submit(attempt);
                }));

        assertEquals("This round has ended.", exception.getMessage());
        assertEquals(List.of(), actionTimes, "the action never runs");
        assertEquals(0, attempts.storedRevision(KEY));
        assertEquals(0, attempts.saves());
    }

    @Test
    void aRetryAfterTheRoundClosedGetsItsSavedReply() {
        SubmitAugmentation command = new SubmitAugmentation(newId(), 0, Optional.empty(), C);
        AttemptReply first = runner.run(PARTICIPANT, ROUND, command, (attempt, now) -> submitting(attempt, command));
        rounds.close();

        AttemptReply retried = runner.run(PARTICIPANT, ROUND, command,
                (attempt, now) -> submitting(attempt, command));

        assertEquals(first, retried);
        assertEquals(1, attempts.storedRevision(KEY));
        assertEquals(1, attempts.saves(), "the retry saves nothing");
    }

    @Test
    void aFinishedPlayersRetriedFinalAnswerAfterTheRoundClosedGetsItsVerdict() {
        PlayerAttempt solved = played(GameMode.GUIDED, solution().toArray(AugmentationMove[]::new));
        attempts.add(KEY, solved);
        SubmitFinalAnswer winning = new SubmitFinalAnswer(newId(), solved.revision(), solved.head(), RIGHT);
        FinalAnswerReply first = runner.run(PARTICIPANT, ROUND, winning,
                (attempt, now) -> attempt.submitFinalAnswer(winning, CHECKER, now));
        rounds.close();

        FinalAnswerReply retried = runner.run(PARTICIPANT, ROUND, winning,
                (attempt, now) -> attempt.submitFinalAnswer(winning, CHECKER, now));

        assertEquals(first, retried);
        assertEquals(AttemptStatus.VERIFIED_FINISHED, retried.status());
        assertEquals(1, attempts.saves(), "the retry saves nothing");
    }

    @Test
    void reusingAnActionIdAfterTheRoundClosedIsRefusedAsClosed() {
        SubmitAugmentation command = new SubmitAugmentation(newId(), 0, Optional.empty(), C);
        runner.run(PARTICIPANT, ROUND, command, (attempt, now) -> submitting(attempt, command));
        rounds.close();
        UndoAugmentation sameId = new UndoAugmentation(command.clientActionId(), 1);

        var exception = assertThrows(RoundClosedException.class, () -> runner.run(PARTICIPANT, ROUND, sameId,
                (attempt, now) -> attempt.undo(sameId)));

        assertEquals("This round has ended.", exception.getMessage());
        assertEquals(1, attempts.storedRevision(KEY));
        assertEquals(1, attempts.saves());
    }

    @Test
    void rejectsAFirstActionOnceTheRoundIsClosed() {
        rounds.close();

        assertThrows(RoundClosedException.class,
                () -> runner.run(OTHER_PARTICIPANT, ROUND, NEW_ACTION, (attempt, now) -> submit(attempt)));

        assertEquals(Optional.empty(), attempts.stored(OTHER_KEY), "no attempt is started");
        assertEquals(0, attempts.saves());
    }

    @Test
    void eachPlayerInARoundGetsOnlyTheirOwnAttempt() {
        PlayerAttempt other = PlayerAttempt.start(network(), GameMode.CHALLENGE);
        attempts.add(OTHER_KEY, other);

        runner.run(OTHER_PARTICIPANT, ROUND, NEW_ACTION, (attempt, now) -> {
            assertSame(other, attempt);
            return submit(attempt);
        });

        assertEquals(1, attempts.storedRevision(OTHER_KEY));
        assertEquals(0, attempts.storedRevision(KEY), "the first player's attempt is untouched");
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1, Long.MIN_VALUE })
    void rejectsNonPositiveIdsBeforeLookingAnythingUp(long invalidId) {
        var badParticipant = assertThrows(InvalidAttemptRequestException.class,
                () -> runner.run(invalidId, ROUND, NEW_ACTION, LOOK));
        var badRound = assertThrows(InvalidAttemptRequestException.class,
                () -> runner.run(PARTICIPANT, invalidId, NEW_ACTION, LOOK));

        assertEquals("Participant ID must be positive", badParticipant.getMessage());
        assertEquals("Round ID must be positive", badRound.getMessage());
        assertEquals(0, attempts.loads());
        assertEquals(List.of(), rounds.asked());
    }

    @Test
    void anActionThatIsRejectedSavesNothing() {
        var exception = assertThrows(HistoryActionRejectedException.class, () -> runner.run(PARTICIPANT, ROUND, NEW_ACTION,
                (attempt, now) -> attempt.undo(new UndoAugmentation(newId(), 0))));

        assertEquals("Nothing to undo.", exception.getMessage());
        assertEquals(0, attempts.storedRevision(KEY));
        assertEquals(0, attempts.saves());
    }

    @Test
    void rejectsMissingDependenciesAndAMissingAction() {
        assertThrows(IllegalArgumentException.class,
                () -> new AttemptActionRunner(null, attempts, roundProblems, rounds, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new AttemptActionRunner(attempts, null, roundProblems, rounds, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new AttemptActionRunner(attempts, attempts, null, rounds, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new AttemptActionRunner(attempts, attempts, roundProblems, null, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new AttemptActionRunner(attempts, attempts, roundProblems, rounds, null));
        assertThrows(IllegalArgumentException.class, () -> runner.<AttemptReply>run(PARTICIPANT, ROUND, NEW_ACTION, null));
        assertThrows(IllegalArgumentException.class, () -> runner.run(PARTICIPANT, ROUND, null, LOOK));
    }

    private static AttemptReply submitting(PlayerAttempt attempt, SubmitAugmentation command) {
        return attempt.submit(command, VALIDATIONS.forMode(attempt.mode()));
    }

    private static AttemptReply submit(PlayerAttempt attempt) {
        return attempt.submit(new SubmitAugmentation(newId(), attempt.revision(), attempt.head(), C),
                VALIDATIONS.forMode(GameMode.CHALLENGE));
    }
}
