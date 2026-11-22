package io.github.cellul4r.max_flow_racer.gameconfiguration.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.ExistingProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.PreviewProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.RoundInput;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.port.GameConfigurationRepository;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.port.GameConfigurationRepository.ConfigurationToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.port.GameConfigurationRepository.NewProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.port.GameConfigurationRepository.RetainedProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.port.GameConfigurationRepository.RoundToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundConfiguration;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GeneratedProblem;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Use-case tests against a mocked repository port. Unstubbed reads return empty results,
 * so unowned and missing configurations need no setup. Database transaction guarantees
 * still require future JPA integration tests.
 */
class GameConfigurationUseCaseTest {
    private static final long OWNER = 12;
    private static final Instant NOW = Instant.parse("2026-11-08T12:00:00Z");

    private final GameConfigurationRepository repository = mock(GameConfigurationRepository.class);
    private final GraphGenerator generator = new GraphGenerator();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final GameConfigurationUseCase useCase = new GameConfigurationUseCase(repository, generator, clock);

    @ParameterizedTest
    @ValueSource(ints = { 1, 2, 3 })
    void createsCompleteSnapshotsAndReconstructsEveryPreviewInOneWrite(int roundCount) {
        stubCreate(1, 100);
        var input = new Input();
        input.title = "  Graph night\n";
        input.description = "  Optional description\n";
        input.difficulty = Difficulty.values()[roundCount - 1];
        input.mode = GameMode.CHALLENGE;
        input.penalties = true;
        input.spectating = true;
        input.rounds = IntStream.rangeClosed(1, roundCount)
                .mapToObj(number -> previewRound(number, number * 7, number - 2L))
                .toList();

        GameConfiguration result = useCase.create(OWNER, input.command());

        ConfigurationToSave saved = capturedCreate();
        List<NewProblem> problems = newProblems(saved);
        assertAll(
                () -> assertEquals(1, result.id()),
                () -> assertEquals(OWNER, result.ownerId()),
                () -> assertEquals(input.title, result.title()),
                () -> assertEquals(input.description, result.description()),
                () -> assertEquals(input.difficulty, result.difficulty()),
                () -> assertEquals(GameMode.CHALLENGE, result.mode()),
                () -> assertTrue(result.penaltiesEnabled()),
                () -> assertTrue(result.spectatingEnabled()),
                () -> assertEquals(0, result.revision()),
                () -> assertEquals(NOW, result.createdAt()),
                () -> assertEquals(NOW, result.updatedAt()),
                () -> assertEquals(roundCount, problems.size()));
        verify(repository, never()).updateIfRevisionMatches(anyLong(), anyLong(), any());
        for (int index = 0; index < roundCount; index++) {
            RoundInput selected = input.rounds.get(index);
            RoundConfiguration round = result.rounds().get(index);
            var payload = problems.get(index);
            var preview = (PreviewProblem) selected.problemSelection();
            GeneratedProblem reconstructed = generator.generate(input.difficulty, preview.requestedSeed());
            assertEquals(new RoundConfiguration(result.id(), index + 1, 100 + index,
                    selected.timeLimitMinutes()), round);
            assertEquals(reconstructed, payload.problem());
            assertEquals(new RoundToSave(selected.roundNumber(), selected.timeLimitMinutes(), payload),
                    saved.rounds().get(index));
            assertEquals(preview.generatorVersion(), payload.problem().provenance().generatorVersion());
            assertNotNull(payload.problem().referenceAnalysis());
            assertEquals(input.difficulty == Difficulty.HARD, payload.problem().cancellationCertificate().isPresent());
        }
        assertThrows(UnsupportedOperationException.class, () -> saved.rounds().clear());
    }

    @Test
    void returnsTheSavedConfigurationWithIdsAssignedByTheAdapter() {
        GameConfiguration adapterResult = configuration(83, OWNER, 0);
        when(repository.create(any())).thenReturn(adapterResult);

        GameConfiguration saved = useCase.create(OWNER, new Input().command());

        assertSame(adapterResult, saved);
        assertInstanceOf(NewProblem.class, capturedCreate().rounds().getFirst().problem());
        verify(repository, never()).findByIdAndOwnerId(anyLong(), anyLong());
    }

    @ParameterizedTest
    @ValueSource(longs = { Long.MIN_VALUE, -1, 0, Long.MAX_VALUE })
    void acceptsFullSignedSeedRangeAndCustomPositiveMinutes(long seed) {
        stubCreate(1, 100);
        var input = new Input();
        input.rounds = List.of(previewRound(1, Integer.MAX_VALUE, seed));

        GameConfiguration result = useCase.create(Long.MAX_VALUE, input.command());

        assertEquals(Long.MAX_VALUE, result.ownerId());
        assertEquals(Integer.MAX_VALUE, result.rounds().getFirst().timeLimitMinutes());
        assertEquals(seed, newProblems(capturedCreate()).getFirst().problem().provenance().requestedSeed());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "   ", "Description" })
    void preservesOptionalDescriptions(String description) {
        stubCreate(1, 100);
        var input = new Input();
        input.description = description;

        assertEquals(description, useCase.create(OWNER, input.command()).description());
    }

    @Test
    void readsClockExactlyOnceForEachWrite() {
        stubCreate(1, 100);
        stubUpdate(200);
        var countingClock = new CountingClock();
        var application = new GameConfigurationUseCase(repository, generator, countingClock);

        GameConfiguration created = application.create(OWNER, new Input().command());

        assertEquals(1, countingClock.reads);
        assertEquals(created.createdAt(), created.updatedAt());
        stubOwned(created);
        GameConfiguration updated = application.updateById(OWNER, created.id(), 0, retainedInput(created).command());
        assertEquals(2, countingClock.reads);
        assertEquals(NOW, updated.updatedAt());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidCommands")
    void rejectsMalformedCommandsBeforeGenerationOrWrites(String name, Consumer<Input> change) {
        GameConfiguration existing = stubOwned(configuration(1, OWNER, 0));
        var mockedGenerator = mock(GraphGenerator.class);
        var application = new GameConfigurationUseCase(repository, mockedGenerator, clock);
        var input = new Input();
        change.accept(input);

        assertThrows(InvalidGameConfigurationException.class, () -> application.create(OWNER, input.command()));
        assertThrows(InvalidGameConfigurationException.class,
                () -> application.updateById(OWNER, existing.id(), 0, input.command()));

        verifyNoInteractions(mockedGenerator);
        assertNoWrites();
    }

    private static Stream<Arguments> invalidCommands() {
        return Stream.of(
                invalid("null title", input -> input.title = null),
                invalid("empty title", input -> input.title = ""),
                invalid("blank title", input -> input.title = " \t\n "),
                invalid("null difficulty", input -> input.difficulty = null),
                invalid("null mode", input -> input.mode = null),
                invalid("Guided penalties", input -> input.penalties = true),
                invalid("no rounds", input -> input.rounds = List.of()),
                invalid("four rounds", input -> input.rounds = List.of(
                        previewRound(1), previewRound(2), previewRound(3), previewRound(4))),
                invalid("duplicate round", input -> input.rounds = List.of(previewRound(1), previewRound(1))),
                invalid("unordered rounds", input -> input.rounds = List.of(previewRound(2), previewRound(1))),
                invalid("missing first", input -> input.rounds = List.of(previewRound(2))),
                invalid("numbering gap", input -> input.rounds = List.of(previewRound(1), previewRound(3))),
                invalid("zero round number", input -> input.rounds = List.of(previewRound(0))),
                invalid("negative round number", input -> input.rounds = List.of(previewRound(-1))),
                invalid("zero minutes", input -> input.rounds = List.of(previewRound(1, 0, 42))),
                invalid("negative minutes", input -> input.rounds = List.of(previewRound(1, -1, 42))),
                invalid("missing selection", input -> input.rounds = List.of(new RoundInput(1, 7, null))),
                invalid("old generator version", input -> input.rounds = List.of(
                        new RoundInput(1, 7, new PreviewProblem(42, "dag-v0")))),
                invalid("nonexact version", input -> input.rounds = List.of(
                        new RoundInput(1, 7, new PreviewProblem(42, "DAG-V1")))),
                invalid("missing version", input -> input.rounds = List.of(
                        new RoundInput(1, 7, new PreviewProblem(42, null)))),
                invalid("invalid last round", input -> input.rounds = List.of(previewRound(1),
                        new RoundInput(2, 7, new PreviewProblem(42, "unsupported")))));
    }

    @Test
    void rejectsNullCommandsAndDependencies() {
        stubOwned(configuration(1, OWNER, 0));
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.create(OWNER, null));
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.updateById(OWNER, 1, 0, null));
        assertThrows(IllegalArgumentException.class, () -> new GameConfigurationUseCase(null, generator, clock));
        assertThrows(IllegalArgumentException.class, () -> new GameConfigurationUseCase(repository, null, clock));
        assertThrows(IllegalArgumentException.class, () -> new GameConfigurationUseCase(repository, generator, null));
        assertNoWrites();
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1, Long.MIN_VALUE })
    void rejectsInvalidCallerAndConfigurationIdsBeforeAccessingRepository(long invalidId) {
        GameConfigurationCommand command = new Input().command();
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.create(invalidId, command));
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.getById(invalidId, 1));
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.getById(OWNER, invalidId));
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.getAllByOwnerId(invalidId));
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.updateById(invalidId, 1, 0, command));
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.updateById(OWNER, invalidId, 0, command));
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.deleteById(invalidId, 1));
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.deleteById(OWNER, invalidId));
        verifyNoInteractions(repository);
    }

    @Test
    void creationRejectsEvenAnExistingProblemBelongingToTheOwner() {
        var existing = stubOwned(configuration(1, OWNER, 0));
        assertThrows(InvalidGameConfigurationException.class,
                () -> useCase.create(OWNER, retainedInput(existing).command()));
        assertNoWrites();
    }

    @Test
    void readsByBothOwnerAndIdAndHidesUnownedConfigurationsLikeMissingOnes() {
        GameConfiguration owned = stubOwned(configuration(1, OWNER, 0));
        stubOwned(configuration(2, OWNER + 1, 0));

        assertSame(owned, useCase.getById(OWNER, 1));
        verify(repository).findByIdAndOwnerId(1, OWNER);
        var unowned = assertThrows(GameConfigurationNotFoundException.class, () -> useCase.getById(OWNER, 2));
        var missing = assertThrows(GameConfigurationNotFoundException.class, () -> useCase.getById(OWNER, 999));
        assertEquals(unowned.getMessage(), missing.getMessage());
        assertThrows(GameConfigurationNotFoundException.class,
                () -> useCase.updateById(OWNER, 2, 0, new Input().command()));
        assertThrows(GameConfigurationNotFoundException.class,
                () -> useCase.updateById(OWNER, 999, 0, new Input().command()));
        verify(repository, never()).findByIdAndOwnerId(2, OWNER + 1);
        assertNoWrites();
    }

    @Test
    void listsOwnedConfigurationsInRepositoryOrderWithAnImmutableDefensiveCopy() {
        GameConfiguration second = configuration(9, OWNER, 0);
        GameConfiguration first = configuration(1, OWNER, 0);
        var repositoryList = new ArrayList<>(List.of(second, first));
        when(repository.findAllByOwnerId(OWNER)).thenReturn(repositoryList);

        List<GameConfiguration> result = useCase.getAllByOwnerId(OWNER);

        assertEquals(List.of(second, first), result);
        verify(repository).findAllByOwnerId(OWNER);
        repositoryList.clear();
        assertEquals(List.of(second, first), result);
        assertThrows(UnsupportedOperationException.class, result::clear);
        List<GameConfiguration> empty = useCase.getAllByOwnerId(999);
        assertTrue(empty.isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> empty.add(first));
        assertNoWrites();
    }

    @Test
    void updatesMetadataAndDurationsWhileKeepingProblemIdsAndCreationMetadata() {
        GameConfiguration previous = stubOwned(configuration(1, OWNER, 7));
        stubUpdate(500);
        var input = retainedInput(previous);
        input.title = "Updated title";
        input.description = "Updated description";
        input.mode = GameMode.CHALLENGE;
        input.penalties = true;
        input.spectating = true;
        input.rounds = List.of(new RoundInput(1, 23, new ExistingProblem(10)),
                new RoundInput(2, 1, new ExistingProblem(11)));
        var mockedGenerator = mock(GraphGenerator.class);
        var application = new GameConfigurationUseCase(repository, mockedGenerator, clock);

        GameConfiguration updated = application.updateById(OWNER, 1, 7, input.command());

        ConfigurationToSave saved = capturedUpdate(1, 7);
        assertAll(
                () -> assertEquals(previous.id(), updated.id()),
                () -> assertEquals(previous.ownerId(), updated.ownerId()),
                () -> assertEquals(previous.createdAt(), updated.createdAt()),
                () -> assertEquals(NOW, updated.updatedAt()),
                () -> assertEquals(8, updated.revision()),
                () -> assertEquals(input.title, updated.title()),
                () -> assertEquals(input.description, updated.description()),
                () -> assertEquals(input.mode, updated.mode()),
                () -> assertTrue(updated.penaltiesEnabled()),
                () -> assertTrue(updated.spectatingEnabled()),
                () -> assertEquals(List.of(new RoundConfiguration(1, 1, 10, 23),
                        new RoundConfiguration(1, 2, 11, 1)), updated.rounds()),
                () -> assertEquals(List.of(new RoundToSave(1, 23, new RetainedProblem(10)),
                        new RoundToSave(2, 1, new RetainedProblem(11))), saved.rounds()),
                () -> assertTrue(newProblems(saved).isEmpty()));
        verify(repository, never()).create(any());
        verifyNoInteractions(mockedGenerator);
    }

    @Test
    void regeneratesOnlySelectedRoundsAndPersistsOnlyTheirNewProblems() {
        GameConfiguration previous = stubOwned(configuration(1, OWNER, 0));
        stubUpdate(735);
        var input = retainedInput(previous);
        input.rounds = List.of(input.rounds.getFirst(), previewRound(2), input.rounds.getLast());

        GameConfiguration updated = useCase.updateById(OWNER, 1, 0, input.command());

        ConfigurationToSave saved = capturedUpdate(1, 0);
        List<NewProblem> problems = newProblems(saved);
        assertEquals(List.of(10L, 735L, 12L), updated.rounds().stream().map(RoundConfiguration::problemId).toList());
        assertEquals(List.of(new NewProblem(generator.generate(Difficulty.EASY, 42))), problems);
        assertEquals(List.of(new RoundToSave(1, 7, new RetainedProblem(10)),
                new RoundToSave(2, 7, problems.getFirst()),
                new RoundToSave(3, 7, new RetainedProblem(12))), saved.rounds());
        assertEquals(previous.rounds().getFirst(), updated.rounds().getFirst());
        assertEquals(previous.rounds().getLast(), updated.rounds().getLast());
        verify(repository, times(1)).findByIdAndOwnerId(1, OWNER);
        verify(repository, never()).create(any());
    }

    @Test
    void allowsReorderingReusingAndRemovingExistingProblemsWithinTheConfiguration() {
        GameConfiguration previous = stubOwned(configuration(1, OWNER, 0));
        stubUpdate(100);
        var input = retainedInput(previous);
        input.rounds = List.of(new RoundInput(1, 7, new ExistingProblem(12)),
                new RoundInput(2, 9, new ExistingProblem(12)));

        GameConfiguration updated = useCase.updateById(OWNER, 1, 0, input.command());

        assertEquals(List.of(12L, 12L), updated.rounds().stream().map(RoundConfiguration::problemId).toList());
        assertTrue(newProblems(capturedUpdate(1, 0)).isEmpty());
        stubOwned(updated);
        input.rounds = List.of(new RoundInput(1, 7, new ExistingProblem(10)));
        assertThrows(InvalidGameConfigurationException.class,
                () -> useCase.updateById(OWNER, 1, 1, input.command()));
        verify(repository, times(1)).updateIfRevisionMatches(anyLong(), anyLong(), any());
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1, Long.MIN_VALUE, 13, 999 })
    void rejectsProblemsOutsideTheCurrentConfigurationBeforeGeneratingAnyRound(long problemId) {
        GameConfiguration previous = stubOwned(configuration(1, OWNER, 0));
        var mockedGenerator = mock(GraphGenerator.class);
        var application = new GameConfigurationUseCase(repository, mockedGenerator, clock);
        var input = retainedInput(previous);
        input.rounds = List.of(previewRound(1), new RoundInput(2, 7, new ExistingProblem(problemId)));

        assertThrows(InvalidGameConfigurationException.class,
                () -> application.updateById(OWNER, 1, 0, input.command()));

        verifyNoInteractions(mockedGenerator);
        assertNoWrites();
    }

    @ParameterizedTest
    @EnumSource(value = Difficulty.class, names = { "MEDIUM", "HARD" })
    void changingDifficultyRequiresPreviewSelectionsForEveryRound(Difficulty difficulty) {
        GameConfiguration previous = stubOwned(configuration(1, OWNER, 0));
        var input = retainedInput(previous);
        input.difficulty = difficulty;
        input.rounds = List.of(previewRound(1), input.rounds.get(1));
        assertThrows(InvalidGameConfigurationException.class,
                () -> useCase.updateById(OWNER, 1, 0, input.command()));
        assertNoWrites();

        stubUpdate(100);
        input.rounds = List.of(previewRound(1), previewRound(2), previewRound(3));
        GameConfiguration updated = useCase.updateById(OWNER, 1, 0, input.command());

        List<NewProblem> problems = newProblems(capturedUpdate(1, 0));
        assertEquals(difficulty, updated.difficulty());
        assertEquals(List.of(100L, 101L, 102L), updated.rounds().stream().map(RoundConfiguration::problemId).toList());
        assertEquals(3, problems.size());
        assertTrue(problems.stream().allMatch(problem -> problem.problem().difficulty() == difficulty));
    }

    @Test
    void unchangedValueUpdatesStillIncrementRevisionExactlyOnce() {
        GameConfiguration previous = stubOwned(configuration(1, OWNER, 0));
        stubUpdate(100);

        GameConfiguration updated = useCase.updateById(OWNER, 1, 0, retainedInput(previous).command());
        stubOwned(updated);
        GameConfiguration updatedAgain = useCase.updateById(OWNER, 1, 1, retainedInput(updated).command());

        assertEquals(1, updated.revision());
        assertEquals(2, updatedAgain.revision());
        assertEquals(previous.rounds(), updatedAgain.rounds());
        assertEquals(previous.title(), updatedAgain.title());
        verify(repository).updateIfRevisionMatches(eq(1L), eq(0L), any());
        verify(repository).updateIfRevisionMatches(eq(1L), eq(1L), any());
    }

    @ParameterizedTest
    @ValueSource(longs = { -1, Long.MIN_VALUE })
    void rejectsNegativeExpectedRevisionsBeforeReading(long revision) {
        assertThrows(InvalidGameConfigurationException.class,
                () -> useCase.updateById(OWNER, 1, revision, new Input().command()));
        verifyNoInteractions(repository);
    }

    @Test
    void staleAndExhaustedRevisionsFailBeforeGenerationOrWrites() {
        stubOwned(configuration(1, OWNER, 2));
        stubOwned(configuration(2, OWNER, Long.MAX_VALUE));
        var mockedGenerator = mock(GraphGenerator.class);
        var application = new GameConfigurationUseCase(repository, mockedGenerator, clock);

        assertThrows(GameConfigurationConflictException.class,
                () -> application.updateById(OWNER, 1, 1, new Input().command()));
        assertThrows(GameConfigurationConflictException.class,
                () -> application.updateById(OWNER, 1, 3, new Input().command()));
        assertThrows(GameConfigurationConflictException.class,
                () -> application.updateById(OWNER, 2, Long.MAX_VALUE, new Input().command()));

        verifyNoInteractions(mockedGenerator);
        assertNoWrites();
    }

    @Test
    void acceptsTheLastRepresentableRevision() {
        GameConfiguration previous = stubOwned(configuration(1, OWNER, Long.MAX_VALUE - 1));
        stubUpdate(100);

        GameConfiguration updated = useCase.updateById(OWNER, 1, Long.MAX_VALUE - 1, retainedInput(previous).command());

        assertEquals(Long.MAX_VALUE, updated.revision());
        assertEquals(Long.MAX_VALUE, capturedUpdate(1, Long.MAX_VALUE - 1).revision());
    }

    @Test
    void aConcurrentUpdateRejectionBecomesConflictWithoutFallbackWrites() {
        stubOwned(configuration(1, OWNER, 0));
        // updateIfRevisionMatches is left unstubbed, so the mock rejects it with Optional.empty().

        assertThrows(GameConfigurationConflictException.class,
                () -> useCase.updateById(OWNER, 1, 0, new Input().command()));

        ConfigurationToSave attempted = capturedUpdate(1, 0);
        assertEquals(1, attempted.revision());
        assertEquals(1, newProblems(attempted).size());
        verify(repository, times(1)).findByIdAndOwnerId(1, OWNER);
        verify(repository, never()).create(any());
        verifyNoMoreInteractions(repository);
    }

    @ParameterizedTest
    @ValueSource(longs = { -7200, -1, 0, 1, 7200 })
    void updateTimestampNeverMovesBackwardAndCreationTimeIsPreserved(long offset) {
        GameConfiguration previous = stubOwned(configuration(1, OWNER, 0));
        stubUpdate(100);
        Instant clockTime = previous.updatedAt().plusSeconds(offset);
        var application = new GameConfigurationUseCase(repository, generator, Clock.fixed(clockTime, ZoneOffset.UTC));

        GameConfiguration updated = application.updateById(OWNER, 1, 0, retainedInput(previous).command());

        assertEquals(previous.createdAt(), updated.createdAt());
        assertEquals(offset > 0 ? clockTime : previous.updatedAt(), updated.updatedAt());
        assertEquals(1, updated.revision());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void generationFailuresPropagateUnchangedWithoutPartialWrites(boolean update) {
        stubOwned(configuration(1, OWNER, 0));
        var mockedGenerator = mock(GraphGenerator.class);
        var application = new GameConfigurationUseCase(repository, mockedGenerator, clock);
        var input = new Input();
        input.rounds = List.of(previewRound(1, 7, 1), previewRound(2, 7, 2));
        when(mockedGenerator.generate(Difficulty.EASY, 1)).thenReturn(generator.generate(Difficulty.EASY, 1));
        var failure = new IllegalArgumentException("Generator failed on second round");
        when(mockedGenerator.generate(Difficulty.EASY, 2)).thenThrow(failure);

        RuntimeException thrown = assertThrows(IllegalArgumentException.class, () -> {
            if (update) {
                application.updateById(OWNER, 1, 0, input.command());
            } else {
                application.create(OWNER, input.command());
            }
        });

        assertSame(failure, thrown);
        assertNoWrites();
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void storageFailuresPropagateUnchangedWithExactlyOneWriteAttempt(boolean update) {
        stubOwned(configuration(1, OWNER, 0));
        var failure = new IllegalArgumentException("Storage failed");
        when(repository.create(any())).thenThrow(failure);
        when(repository.updateIfRevisionMatches(anyLong(), anyLong(), any())).thenThrow(failure);

        RuntimeException thrown = assertThrows(IllegalArgumentException.class, () -> {
            if (update) {
                useCase.updateById(OWNER, 1, 0, new Input().command());
            } else {
                useCase.create(OWNER, new Input().command());
            }
        });

        assertSame(failure, thrown);
        verify(repository, times(update ? 0 : 1)).create(any());
        verify(repository, times(update ? 1 : 0)).updateIfRevisionMatches(anyLong(), anyLong(), any());
    }

    @Test
    void deletesOnlyTheOwnedConfigurationWithOneOwnerScopedCall() {
        when(repository.deleteByIdAndOwnerId(1, OWNER)).thenReturn(true);

        useCase.deleteById(OWNER, 1);

        verify(repository).deleteByIdAndOwnerId(1, OWNER);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void deletingUnownedConfigurationsFailsLikeMissingOnesWithoutRemovingAnything() {
        // Another owner's configuration 2 exists; deleting it as OWNER must not match it.
        when(repository.deleteByIdAndOwnerId(2, OWNER + 1)).thenReturn(true);

        var unowned = assertThrows(GameConfigurationNotFoundException.class, () -> useCase.deleteById(OWNER, 2));
        var missing = assertThrows(GameConfigurationNotFoundException.class, () -> useCase.deleteById(OWNER, 999));

        assertEquals(unowned.getMessage(), missing.getMessage());
        verify(repository).deleteByIdAndOwnerId(2, OWNER);
        verify(repository).deleteByIdAndOwnerId(999, OWNER);
        verify(repository, never()).deleteByIdAndOwnerId(2, OWNER + 1);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void deleteStorageFailuresPropagateUnchangedWithExactlyOneDeleteAttempt() {
        var failure = new IllegalStateException("Storage failed");
        when(repository.deleteByIdAndOwnerId(1, OWNER)).thenThrow(failure);

        RuntimeException thrown = assertThrows(IllegalStateException.class, () -> useCase.deleteById(OWNER, 1));

        assertSame(failure, thrown);
        verify(repository, times(1)).deleteByIdAndOwnerId(1, OWNER);
        verifyNoMoreInteractions(repository);
    }

    private void assertNoWrites() {
        verify(repository, never()).create(any());
        verify(repository, never()).updateIfRevisionMatches(anyLong(), anyLong(), any());
        verify(repository, never()).deleteByIdAndOwnerId(anyLong(), anyLong());
    }

    /** Makes the repository return this configuration for its own ID and owner only. */
    private GameConfiguration stubOwned(GameConfiguration configuration) {
        when(repository.findByIdAndOwnerId(configuration.id(), configuration.ownerId()))
                .thenReturn(Optional.of(configuration));
        return configuration;
    }

    /** Makes create return the saved snapshot with the given adapter-assigned IDs. */
    private void stubCreate(long configurationId, long firstNewProblemId) {
        when(repository.create(any())).thenAnswer(invocation ->
                saved(configurationId, invocation.<ConfigurationToSave>getArgument(0), firstNewProblemId));
    }

    /** Makes every update succeed, assigning sequential IDs to new problems. */
    private void stubUpdate(long firstNewProblemId) {
        when(repository.updateIfRevisionMatches(anyLong(), anyLong(), any())).thenAnswer(invocation ->
                Optional.of(saved(invocation.<Long>getArgument(0), invocation.<ConfigurationToSave>getArgument(2),
                        firstNewProblemId)));
    }

    private ConfigurationToSave capturedCreate() {
        var captor = ArgumentCaptor.forClass(ConfigurationToSave.class);
        verify(repository).create(captor.capture());
        return captor.getValue();
    }

    private ConfigurationToSave capturedUpdate(long id, long expectedRevision) {
        var captor = ArgumentCaptor.forClass(ConfigurationToSave.class);
        verify(repository).updateIfRevisionMatches(eq(id), eq(expectedRevision), captor.capture());
        return captor.getValue();
    }

    private static List<NewProblem> newProblems(ConfigurationToSave configuration) {
        return configuration.rounds().stream()
                .map(RoundToSave::problem)
                .filter(NewProblem.class::isInstance)
                .map(NewProblem.class::cast)
                .toList();
    }

    /** What an adapter returns after saving: retained problems keep IDs, new ones get sequential IDs. */
    private static GameConfiguration saved(long id, ConfigurationToSave configuration, long firstNewProblemId) {
        long nextProblemId = firstNewProblemId;
        var rounds = new ArrayList<RoundConfiguration>();
        for (var round : configuration.rounds()) {
            long problemId = switch (round.problem()) {
                case RetainedProblem retained -> retained.problemId();
                case NewProblem ignored -> nextProblemId++;
            };
            rounds.add(new RoundConfiguration(id, round.roundNumber(), problemId, round.timeLimitMinutes()));
        }
        return new GameConfiguration(id, configuration.ownerId(), configuration.title(),
                configuration.description(), configuration.difficulty(), configuration.mode(),
                configuration.penaltiesEnabled(), configuration.spectatingEnabled(), configuration.revision(),
                configuration.createdAt(), configuration.updatedAt(), rounds);
    }

    private static GameConfiguration configuration(long id, long ownerId, long revision) {
        return new GameConfiguration(id, ownerId, "Game", null, Difficulty.EASY,
                GameMode.GUIDED, false, false, revision, NOW.minusSeconds(3600), NOW.minusSeconds(60),
                List.of(new RoundConfiguration(id, 1, 10, 7), new RoundConfiguration(id, 2, 11, 7),
                        new RoundConfiguration(id, 3, 12, 7)));
    }

    private Input retainedInput(GameConfiguration configuration) {
        var input = new Input();
        input.title = configuration.title();
        input.description = configuration.description();
        input.difficulty = configuration.difficulty();
        input.mode = configuration.mode();
        input.penalties = configuration.penaltiesEnabled();
        input.spectating = configuration.spectatingEnabled();
        input.rounds = configuration.rounds().stream().map(round -> new RoundInput(round.roundNumber(),
                round.timeLimitMinutes(), new ExistingProblem(round.problemId()))).toList();
        return input;
    }

    private static Arguments invalid(String name, Consumer<Input> change) {
        return Arguments.of(name, change);
    }

    private static RoundInput previewRound(int number) {
        return previewRound(number, 7, 42);
    }

    private static RoundInput previewRound(int number, int minutes, long seed) {
        return new RoundInput(number, minutes, new PreviewProblem(seed, GraphGenerator.VERSION));
    }

    private static final class Input {
        private String title = "Game";
        private String description;
        private Difficulty difficulty = Difficulty.EASY;
        private GameMode mode = GameMode.GUIDED;
        private boolean penalties;
        private boolean spectating;
        private List<RoundInput> rounds = List.of(previewRound(1));

        private GameConfigurationCommand command() {
            return new GameConfigurationCommand(title, description, difficulty, mode, penalties, spectating, rounds);
        }
    }

    private static final class CountingClock extends Clock {
        private int reads;

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(NOW, zone);
        }

        @Override
        public Instant instant() {
            reads++;
            return NOW;
        }
    }
}
