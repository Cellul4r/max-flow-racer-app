package io.github.cellul4r.max_flow_racer.gameconfiguration.application;

import static io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.ExistingProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.RoundInput;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationFixtures.CountingClock;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationFixtures.Input;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.NewProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.RetainedProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.RoundToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.LoadGameConfigurationGateway;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.UpdateGameConfigurationGateway;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.InvalidGameConfigurationException;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundConfiguration;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;

class UpdateGameConfigurationUseCaseTest {
    private final LoadGameConfigurationGateway loadGateway = mock(LoadGameConfigurationGateway.class);
    private final UpdateGameConfigurationGateway updateGateway = mock(UpdateGameConfigurationGateway.class);
    private final GraphGenerator generator = new GraphGenerator();
    private final UpdateGameConfigurationUseCase useCase = useCase(generator, fixedClock());

    private UpdateGameConfigurationUseCase useCase(GraphGenerator graphGenerator, Clock clock) {
        return new UpdateGameConfigurationUseCase(loadGateway, updateGateway, new GameConfigurationCommandValidator(),
                new ConfigurationSnapshotFactory(graphGenerator), clock);
    }

    @Test
    void updatesMetadataAndDurationsWhileKeepingProblemIdsAndCreationMetadata() {
        GameConfiguration previous = stubOwned(loadGateway, configuration(1, OWNER, 7));
        stubUpdate(updateGateway, 500);
        var input = retainedInput(previous);
        input.title = "Updated title";
        input.description = "Updated description";
        input.mode = GameMode.CHALLENGE;
        input.penalties = true;
        input.spectating = true;
        input.rounds = List.of(new RoundInput(1, 23, new ExistingProblem(10)),
                new RoundInput(2, 1, new ExistingProblem(11)));

        GameConfiguration updated = useCase.execute(OWNER, 1, 7, input.command());

        ConfigurationToSave saved = capturedUpdate(updateGateway, 1, 7);
        assertAll(
                () -> assertEquals(previous.id(), updated.id()),
                () -> assertEquals(previous.ownerId(), updated.ownerId()),
                () -> assertEquals(previous.createdAt(), updated.createdAt()),
                () -> assertEquals(NOW, updated.updatedAt()),
                () -> assertEquals(8, updated.revision()),
                () -> assertEquals(input.title, updated.settings().title()),
                () -> assertEquals(input.description, updated.settings().description()),
                () -> assertEquals(input.mode, updated.settings().mode()),
                () -> assertTrue(updated.settings().penaltiesEnabled()),
                () -> assertTrue(updated.settings().spectatingEnabled()),
                () -> assertEquals(List.of(new RoundConfiguration(1, 1, 10, 23),
                        new RoundConfiguration(1, 2, 11, 1)), updated.rounds()),
                () -> assertEquals(List.of(new RoundToSave(1, 23, new RetainedProblem(10)),
                        new RoundToSave(2, 1, new RetainedProblem(11))), saved.rounds()),
                () -> assertTrue(newProblems(saved).isEmpty()));
    }

    @Test
    void regeneratesOnlySelectedRoundsAndPersistsOnlyTheirNewProblems() {
        GameConfiguration previous = stubOwned(loadGateway, configuration(1, OWNER, 0));
        stubUpdate(updateGateway, 735);
        var input = retainedInput(previous);
        input.rounds = List.of(input.rounds.getFirst(), previewRound(2), input.rounds.getLast());

        GameConfiguration updated = useCase.execute(OWNER, 1, 0, input.command());

        ConfigurationToSave saved = capturedUpdate(updateGateway, 1, 0);
        List<NewProblem> problems = newProblems(saved);
        assertEquals(List.of(10L, 735L, 12L), updated.rounds().stream().map(RoundConfiguration::problemId).toList());
        assertEquals(List.of(new NewProblem(generator.generate(Difficulty.EASY, 42))), problems);
        assertEquals(List.of(new RoundToSave(1, 7, new RetainedProblem(10)),
                new RoundToSave(2, 7, problems.getFirst()),
                new RoundToSave(3, 7, new RetainedProblem(12))), saved.rounds());
        assertEquals(previous.rounds().getFirst(), updated.rounds().getFirst());
        assertEquals(previous.rounds().getLast(), updated.rounds().getLast());
        verify(loadGateway, times(1)).findByIdAndOwnerId(1, OWNER);
    }

    @Test
    void allowsReorderingReusingAndRemovingExistingProblemsWithinTheConfiguration() {
        GameConfiguration previous = stubOwned(loadGateway, configuration(1, OWNER, 0));
        stubUpdate(updateGateway, 100);
        var input = retainedInput(previous);
        input.rounds = List.of(new RoundInput(1, 7, new ExistingProblem(12)),
                new RoundInput(2, 9, new ExistingProblem(12)));

        GameConfiguration updated = useCase.execute(OWNER, 1, 0, input.command());

        assertEquals(List.of(12L, 12L), updated.rounds().stream().map(RoundConfiguration::problemId).toList());
        assertTrue(newProblems(capturedUpdate(updateGateway, 1, 0)).isEmpty());
        stubOwned(loadGateway, updated);
        input.rounds = List.of(new RoundInput(1, 7, new ExistingProblem(10)));
        assertThrows(InvalidGameConfigurationException.class,
                () -> useCase.execute(OWNER, 1, 1, input.command()));
        verify(updateGateway, times(1)).updateIfRevisionMatches(anyLong(), anyLong(), any());
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1, Long.MIN_VALUE, 13, 999 })
    void rejectsProblemsOutsideTheCurrentConfigurationWithoutWrites(long problemId) {
        GameConfiguration previous = stubOwned(loadGateway, configuration(1, OWNER, 0));
        var input = retainedInput(previous);
        input.rounds = List.of(previewRound(1), new RoundInput(2, 7, new ExistingProblem(problemId)));

        var thrown = assertThrows(InvalidGameConfigurationException.class,
                () -> useCase.execute(OWNER, 1, 0, input.command()));

        assertNeedsNewProblem(thrown, 1);
        verifyNoInteractions(updateGateway);
    }

    @ParameterizedTest
    @EnumSource(value = Difficulty.class, names = { "MEDIUM", "HARD" })
    void changingDifficultyRequiresPreviewSelectionsForEveryRound(Difficulty difficulty) {
        GameConfiguration previous = stubOwned(loadGateway, configuration(1, OWNER, 0));
        var input = retainedInput(previous);
        input.difficulty = difficulty;
        input.rounds = List.of(previewRound(1), input.rounds.get(1));
        var thrown = assertThrows(InvalidGameConfigurationException.class,
                () -> useCase.execute(OWNER, 1, 0, input.command()));
        assertNeedsNewProblem(thrown, 1);
        verifyNoInteractions(updateGateway);

        stubUpdate(updateGateway, 100);
        input.rounds = List.of(previewRound(1), previewRound(2), previewRound(3));
        GameConfiguration updated = useCase.execute(OWNER, 1, 0, input.command());

        List<NewProblem> problems = newProblems(capturedUpdate(updateGateway, 1, 0));
        assertEquals(difficulty, updated.settings().difficulty());
        assertEquals(List.of(100L, 101L, 102L), updated.rounds().stream().map(RoundConfiguration::problemId).toList());
        assertEquals(3, problems.size());
        assertTrue(problems.stream().allMatch(problem -> problem.problem().difficulty() == difficulty));
    }

    @Test
    void unchangedValueUpdatesStillIncrementRevisionExactlyOnce() {
        GameConfiguration previous = stubOwned(loadGateway, configuration(1, OWNER, 0));
        stubUpdate(updateGateway, 100);

        GameConfiguration updated = useCase.execute(OWNER, 1, 0, retainedInput(previous).command());
        stubOwned(loadGateway, updated);
        GameConfiguration updatedAgain = useCase.execute(OWNER, 1, 1, retainedInput(updated).command());

        assertEquals(1, updated.revision());
        assertEquals(2, updatedAgain.revision());
        assertEquals(previous.rounds(), updatedAgain.rounds());
        assertEquals(previous.settings().title(), updatedAgain.settings().title());
        verify(updateGateway).updateIfRevisionMatches(eq(1L), eq(0L), any());
        verify(updateGateway).updateIfRevisionMatches(eq(1L), eq(1L), any());
    }

    @Test
    void readsClockExactlyOnce() {
        GameConfiguration previous = stubOwned(loadGateway, configuration(1, OWNER, 0));
        stubUpdate(updateGateway, 200);
        var countingClock = new CountingClock();

        GameConfiguration updated = useCase(generator, countingClock)
                .execute(OWNER, previous.id(), 0, retainedInput(previous).command());

        assertEquals(1, countingClock.reads);
        assertEquals(NOW, updated.updatedAt());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource(INVALID_COMMANDS)
    void rejectsMalformedCommandsWithoutWrites(String name, Consumer<Input> change) {
        GameConfiguration existing = stubOwned(loadGateway, configuration(1, OWNER, 0));
        var input = new Input();
        change.accept(input);

        assertThrows(InvalidGameConfigurationException.class,
                () -> useCase.execute(OWNER, existing.id(), 0, input.command()));

        verifyNoInteractions(updateGateway);
    }

    @Test
    void rejectsNullCommandsAndDependencies() {
        stubOwned(loadGateway, configuration(1, OWNER, 0));
        var validator = new GameConfigurationCommandValidator();
        var snapshots = new ConfigurationSnapshotFactory(generator);
        var clock = fixedClock();

        assertThrows(InvalidGameConfigurationException.class, () -> useCase.execute(OWNER, 1, 0, null));
        assertThrows(IllegalArgumentException.class,
                () -> new UpdateGameConfigurationUseCase(null, updateGateway, validator, snapshots, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new UpdateGameConfigurationUseCase(loadGateway, null, validator, snapshots, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new UpdateGameConfigurationUseCase(loadGateway, updateGateway, null, snapshots, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new UpdateGameConfigurationUseCase(loadGateway, updateGateway, validator, null, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new UpdateGameConfigurationUseCase(loadGateway, updateGateway, validator, snapshots, null));
        verifyNoInteractions(updateGateway);
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1, Long.MIN_VALUE })
    void rejectsInvalidCallerAndConfigurationIdsBeforeAccessingGateways(long invalidId) {
        GameConfigurationCommand command = new Input().command();
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.execute(invalidId, 1, 0, command));
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.execute(OWNER, invalidId, 0, command));
        verifyNoInteractions(loadGateway, updateGateway);
    }

    @Test
    void updatingUnownedConfigurationsFailsLikeMissingOnesWithoutWrites() {
        stubOwned(loadGateway, configuration(2, OWNER + 1, 0));

        var unowned = assertThrows(GameConfigurationNotFoundException.class,
                () -> useCase.execute(OWNER, 2, 0, new Input().command()));
        var missing = assertThrows(GameConfigurationNotFoundException.class,
                () -> useCase.execute(OWNER, 999, 0, new Input().command()));

        assertEquals(unowned.getMessage(), missing.getMessage());
        verify(loadGateway, never()).findByIdAndOwnerId(2, OWNER + 1);
        verifyNoInteractions(updateGateway);
    }

    @ParameterizedTest
    @ValueSource(longs = { -1, Long.MIN_VALUE })
    void rejectsNegativeExpectedRevisionsBeforeReading(long revision) {
        assertThrows(InvalidGameConfigurationException.class,
                () -> useCase.execute(OWNER, 1, revision, new Input().command()));
        verifyNoInteractions(loadGateway, updateGateway);
    }

    @Test
    void staleAndExhaustedRevisionsFailWithoutWrites() {
        stubOwned(loadGateway, configuration(1, OWNER, 2));
        stubOwned(loadGateway, configuration(2, OWNER, Long.MAX_VALUE));

        assertThrows(GameConfigurationConflictException.class,
                () -> useCase.execute(OWNER, 1, 1, new Input().command()));
        assertThrows(GameConfigurationConflictException.class,
                () -> useCase.execute(OWNER, 1, 3, new Input().command()));
        assertThrows(GameConfigurationConflictException.class,
                () -> useCase.execute(OWNER, 2, Long.MAX_VALUE, new Input().command()));

        verifyNoInteractions(updateGateway);
    }

    @Test
    void acceptsTheLastRepresentableRevision() {
        GameConfiguration previous = stubOwned(loadGateway, configuration(1, OWNER, Long.MAX_VALUE - 1));
        stubUpdate(updateGateway, 100);

        GameConfiguration updated = useCase.execute(OWNER, 1, Long.MAX_VALUE - 1, retainedInput(previous).command());

        assertEquals(Long.MAX_VALUE, updated.revision());
        assertEquals(Long.MAX_VALUE, capturedUpdate(updateGateway, 1, Long.MAX_VALUE - 1).revision());
    }

    @Test
    void aConcurrentUpdateRejectionBecomesConflictWithoutFallbackWrites() {
        stubOwned(loadGateway, configuration(1, OWNER, 0));
        // updateIfRevisionMatches is left unstubbed, so the mock rejects it with Optional.empty().

        assertThrows(GameConfigurationConflictException.class,
                () -> useCase.execute(OWNER, 1, 0, new Input().command()));

        ConfigurationToSave attempted = capturedUpdate(updateGateway, 1, 0);
        assertEquals(1, attempted.revision());
        assertEquals(1, newProblems(attempted).size());
        verify(loadGateway, times(1)).findByIdAndOwnerId(1, OWNER);
        verifyNoMoreInteractions(loadGateway, updateGateway);
    }

    @ParameterizedTest
    @ValueSource(longs = { -7200, -1, 0, 1, 7200 })
    void updateTimestampNeverMovesBackwardAndCreationTimeIsPreserved(long offset) {
        GameConfiguration previous = stubOwned(loadGateway, configuration(1, OWNER, 0));
        stubUpdate(updateGateway, 100);
        Instant clockTime = previous.updatedAt().plusSeconds(offset);

        GameConfiguration updated = useCase(generator, Clock.fixed(clockTime, ZoneOffset.UTC))
                .execute(OWNER, 1, 0, retainedInput(previous).command());

        assertEquals(previous.createdAt(), updated.createdAt());
        assertEquals(offset > 0 ? clockTime : previous.updatedAt(), updated.updatedAt());
        assertEquals(1, updated.revision());
    }

    @Test
    void generationFailuresPropagateUnchangedWithoutPartialWrites() {
        stubOwned(loadGateway, configuration(1, OWNER, 0));
        // A test double is needed here: no valid input makes the real generator fail.
        var mockedGenerator = mock(GraphGenerator.class);
        var input = new Input();
        input.rounds = List.of(previewRound(1, 7, 1), previewRound(2, 7, 2));
        when(mockedGenerator.generate(Difficulty.EASY, 1)).thenReturn(generator.generate(Difficulty.EASY, 1));
        var failure = new IllegalArgumentException("Generator failed on second round");
        when(mockedGenerator.generate(Difficulty.EASY, 2)).thenThrow(failure);

        RuntimeException thrown = assertThrows(IllegalArgumentException.class,
                () -> useCase(mockedGenerator, fixedClock()).execute(OWNER, 1, 0, input.command()));

        assertSame(failure, thrown);
        verifyNoInteractions(updateGateway);
    }

    @Test
    void storageFailuresPropagateUnchangedWithExactlyOneWriteAttempt() {
        stubOwned(loadGateway, configuration(1, OWNER, 0));
        var failure = new IllegalArgumentException("Storage failed");
        when(updateGateway.updateIfRevisionMatches(anyLong(), anyLong(), any())).thenThrow(failure);

        RuntimeException thrown = assertThrows(IllegalArgumentException.class,
                () -> useCase.execute(OWNER, 1, 0, new Input().command()));

        assertSame(failure, thrown);
        verify(updateGateway, times(1)).updateIfRevisionMatches(anyLong(), anyLong(), any());
    }
}
