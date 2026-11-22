package io.github.cellul4r.max_flow_racer.gameconfiguration.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GameConfigurationUseCaseTest {
    private static final long OWNER = 12;
    private static final Instant NOW = Instant.parse("2026-11-08T12:00:00Z");

    private final RepositoryDouble repository = new RepositoryDouble();
    private final GraphGenerator generator = new GraphGenerator();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final GameConfigurationUseCase useCase = new GameConfigurationUseCase(repository, generator, clock);

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void createsCompleteSnapshotsAndReconstructsEveryPreviewInOneWrite(int roundCount) {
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
                () -> assertEquals(1, repository.creates),
                () -> assertEquals(0, repository.updates),
                () -> assertEquals(1, repository.configurationAllocations),
                () -> assertEquals(roundCount, repository.problemAllocations),
                () -> assertSame(result, repository.lastSaved),
                () -> assertSame(result, repository.configurations.get(result.id())),
                () -> assertEquals(roundCount, repository.lastProblems.size()));
        for (int index = 0; index < roundCount; index++) {
            RoundInput selected = input.rounds.get(index);
            RoundConfiguration round = result.rounds().get(index);
            var payload = repository.lastProblems.get(index);
            var preview = (PreviewProblem) selected.problemSelection();
            GeneratedProblem reconstructed = generator.generate(input.difficulty, preview.requestedSeed());
            assertEquals(new RoundConfiguration(result.id(), index + 1, 100 + index,
                    selected.timeLimitMinutes()), round);
            assertEquals(reconstructed, payload.problem());
            assertEquals(reconstructed, repository.problems.get(round.problemId()));
            assertEquals(new RoundToSave(selected.roundNumber(), selected.timeLimitMinutes(), payload),
                    repository.lastConfiguration.rounds().get(index));
            assertEquals(preview.generatorVersion(), payload.problem().provenance().generatorVersion());
            assertNotNull(payload.problem().referenceAnalysis());
            assertEquals(input.difficulty == Difficulty.HARD, payload.problem().cancellationCertificate().isPresent());
        }
        assertThrows(UnsupportedOperationException.class, () -> repository.lastProblems.clear());
        assertThrows(UnsupportedOperationException.class, () -> repository.lastConfiguration.rounds().clear());
    }

    @Test
    void returnsTheSavedConfigurationWithIdsAssignedByTheAdapter() {
        repository.nextConfigurationId = 83;
        repository.nextProblemId = 9001;

        GameConfiguration saved = useCase.create(OWNER, new Input().command());

        assertSame(repository.lastSaved, saved);
        assertEquals(83, saved.id());
        assertEquals(9001, saved.rounds().getFirst().problemId());
        assertEquals(83, saved.rounds().getFirst().configurationId());
        assertInstanceOf(NewProblem.class, repository.lastConfiguration.rounds().getFirst().problem());
        assertEquals(1, repository.creates);
        assertEquals(0, repository.reads);
    }

    @ParameterizedTest
    @ValueSource(longs = {Long.MIN_VALUE, -1, 0, Long.MAX_VALUE})
    void acceptsFullSignedSeedRangeAndCustomPositiveMinutes(long seed) {
        var input = new Input();
        input.rounds = List.of(previewRound(1, Integer.MAX_VALUE, seed));

        GameConfiguration result = useCase.create(Long.MAX_VALUE, input.command());

        assertEquals(Long.MAX_VALUE, result.ownerId());
        assertEquals(Integer.MAX_VALUE, result.rounds().getFirst().timeLimitMinutes());
        assertEquals(seed, repository.lastProblems.getFirst().problem().provenance().requestedSeed());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "Description"})
    void preservesOptionalDescriptions(String description) {
        var input = new Input();
        input.description = description;

        assertEquals(description, useCase.create(OWNER, input.command()).description());
    }

    @Test
    void readsClockExactlyOnceForEachWrite() {
        var countingClock = new CountingClock();
        var application = new GameConfigurationUseCase(repository, generator, countingClock);

        GameConfiguration created = application.create(OWNER, new Input().command());

        assertEquals(1, countingClock.reads);
        assertEquals(created.createdAt(), created.updatedAt());
        GameConfiguration updated = application.updateById(OWNER, created.id(), 0, retainedInput(created).command());
        assertEquals(2, countingClock.reads);
        assertEquals(NOW, updated.updatedAt());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidCommands")
    void rejectsMalformedCommandsBeforeGenerationOrWrites(String name, Consumer<Input> change) {
        GameConfiguration existing = storeConfiguration(1, OWNER, 0);
        var mockedGenerator = mock(GraphGenerator.class);
        var application = new GameConfigurationUseCase(repository, mockedGenerator, clock);
        var input = new Input();
        change.accept(input);

        assertThrows(InvalidGameConfigurationException.class, () -> application.create(OWNER, input.command()));
        assertThrows(InvalidGameConfigurationException.class,
                () -> application.updateById(OWNER, existing.id(), 0, input.command()));

        verifyNoInteractions(mockedGenerator);
        assertNoPreparationOrWrites();
    }

    private static Stream<Arguments> invalidCommands() {
        return Stream.of(
                invalid("null title", input -> input.title = null),
                invalid("empty title", input -> input.title = ""),
                invalid("blank title", input -> input.title = " \t\n\u2003"),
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
        storeConfiguration(1, OWNER, 0);
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.create(OWNER, null));
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.updateById(OWNER, 1, 0, null));
        assertThrows(IllegalArgumentException.class, () -> new GameConfigurationUseCase(null, generator, clock));
        assertThrows(IllegalArgumentException.class, () -> new GameConfigurationUseCase(repository, null, clock));
        assertThrows(IllegalArgumentException.class, () -> new GameConfigurationUseCase(repository, generator, null));
        assertNoPreparationOrWrites();
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, Long.MIN_VALUE})
    void rejectsInvalidCallerAndConfigurationIdsBeforeAccessingRepository(long invalidId) {
        GameConfigurationCommand command = new Input().command();
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.create(invalidId, command));
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.getById(invalidId, 1));
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.getById(OWNER, invalidId));
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.getAllByOwnerId(invalidId));
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.updateById(invalidId, 1, 0, command));
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.updateById(OWNER, invalidId, 0, command));
        assertEquals(0, repository.reads);
        assertNoPreparationOrWrites();
    }

    @Test
    void creationRejectsEvenAnExistingProblemBelongingToTheOwner() {
        var existing = storeConfiguration(1, OWNER, 0);
        assertThrows(InvalidGameConfigurationException.class,
                () -> useCase.create(OWNER, retainedInput(existing).command()));
        assertNoPreparationOrWrites();
    }

    @Test
    void readsByBothOwnerAndIdAndHidesUnownedConfigurationsLikeMissingOnes() {
        GameConfiguration owned = storeConfiguration(1, OWNER, 0);
        storeConfiguration(2, OWNER + 1, 0);

        assertSame(owned, useCase.getById(OWNER, 1));
        assertEquals(1, repository.queriedId);
        assertEquals(OWNER, repository.queriedOwner);
        var unowned = assertThrows(GameConfigurationNotFoundException.class, () -> useCase.getById(OWNER, 2));
        var missing = assertThrows(GameConfigurationNotFoundException.class, () -> useCase.getById(OWNER, 999));
        assertEquals(unowned.getMessage(), missing.getMessage());
        assertThrows(GameConfigurationNotFoundException.class,
                () -> useCase.updateById(OWNER, 2, 0, new Input().command()));
        assertThrows(GameConfigurationNotFoundException.class,
                () -> useCase.updateById(OWNER, 999, 0, new Input().command()));
        assertNoPreparationOrWrites();
    }

    @Test
    void listsOwnedConfigurationsInRepositoryOrderWithAnImmutableDefensiveCopy() {
        GameConfiguration second = storeConfiguration(9, OWNER, 0);
        storeConfiguration(2, OWNER + 1, 0);
        GameConfiguration first = storeConfiguration(1, OWNER, 0);

        List<GameConfiguration> result = useCase.getAllByOwnerId(OWNER);

        assertEquals(List.of(second, first), result);
        assertEquals(OWNER, repository.queriedOwner);
        repository.lastReadList.clear();
        assertEquals(List.of(second, first), result);
        assertThrows(UnsupportedOperationException.class, result::clear);
        List<GameConfiguration> empty = useCase.getAllByOwnerId(999);
        assertTrue(empty.isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> empty.add(first));
        assertNoPreparationOrWrites();
    }

    @Test
    void updatesMetadataAndDurationsWhileKeepingProblemIdsAndCreationMetadata() {
        GameConfiguration previous = storeConfiguration(1, OWNER, 7);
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
                () -> assertEquals(0, repository.creates),
                () -> assertEquals(1, repository.updates),
                () -> assertEquals(7, repository.expectedRevision),
                () -> assertEquals(previous.id(), repository.updatedId),
                () -> assertSame(repository.lastSaved, updated),
                () -> assertEquals(List.of(new RoundToSave(1, 23, new RetainedProblem(10)),
                        new RoundToSave(2, 1, new RetainedProblem(11))), repository.lastConfiguration.rounds()),
                () -> assertTrue(repository.lastProblems.isEmpty()),
                () -> assertEquals(0, repository.configurationAllocations),
                () -> assertEquals(0, repository.problemAllocations));
        verifyNoInteractions(mockedGenerator);
    }

    @Test
    void regeneratesOnlySelectedRoundsAndPersistsOnlyTheirNewProblems() {
        GameConfiguration previous = storeConfiguration(1, OWNER, 0);
        var input = retainedInput(previous);
        input.rounds = List.of(input.rounds.getFirst(), previewRound(2), input.rounds.getLast());
        repository.nextProblemId = 735;

        GameConfiguration updated = useCase.updateById(OWNER, 1, 0, input.command());

        assertSame(repository.lastSaved, updated);
        assertEquals(List.of(10L, 735L, 12L), updated.rounds().stream().map(RoundConfiguration::problemId).toList());
        assertEquals(1, repository.problemAllocations);
        assertEquals(0, repository.configurationAllocations);
        assertEquals(1, repository.updates);
        assertEquals(0, repository.creates);
        assertEquals(1, repository.reads);
        assertEquals(List.of(new NewProblem(
                generator.generate(Difficulty.EASY, 42))), repository.lastProblems);
        assertEquals(List.of(new RoundToSave(1, 7, new RetainedProblem(10)),
                new RoundToSave(2, 7, repository.lastProblems.getFirst()),
                new RoundToSave(3, 7, new RetainedProblem(12))), repository.lastConfiguration.rounds());
        assertEquals(repository.lastProblems.getFirst().problem(), repository.problems.get(735L));
        assertEquals(previous.rounds().getFirst(), updated.rounds().getFirst());
        assertEquals(previous.rounds().getLast(), updated.rounds().getLast());
    }

    @Test
    void allowsReorderingReusingAndRemovingExistingProblemsWithinTheConfiguration() {
        GameConfiguration previous = storeConfiguration(1, OWNER, 0);
        var input = retainedInput(previous);
        input.rounds = List.of(new RoundInput(1, 7, new ExistingProblem(12)),
                new RoundInput(2, 9, new ExistingProblem(12)));

        GameConfiguration updated = useCase.updateById(OWNER, 1, 0, input.command());

        assertEquals(List.of(12L, 12L), updated.rounds().stream().map(RoundConfiguration::problemId).toList());
        assertTrue(repository.lastProblems.isEmpty());
        input.rounds = List.of(new RoundInput(1, 7, new ExistingProblem(10)));
        assertThrows(InvalidGameConfigurationException.class,
                () -> useCase.updateById(OWNER, 1, 1, input.command()));
        assertEquals(1, repository.updates);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, Long.MIN_VALUE, 13, 999})
    void rejectsProblemsOutsideTheCurrentConfigurationBeforeGeneratingAnyRound(long problemId) {
        GameConfiguration previous = storeConfiguration(1, OWNER, 0);
        var mockedGenerator = mock(GraphGenerator.class);
        var application = new GameConfigurationUseCase(repository, mockedGenerator, clock);
        var input = retainedInput(previous);
        input.rounds = List.of(previewRound(1), new RoundInput(2, 7, new ExistingProblem(problemId)));

        assertThrows(InvalidGameConfigurationException.class,
                () -> application.updateById(OWNER, 1, 0, input.command()));

        verifyNoInteractions(mockedGenerator);
        assertNoPreparationOrWrites();
    }

    @ParameterizedTest
    @EnumSource(value = Difficulty.class, names = {"MEDIUM", "HARD"})
    void changingDifficultyRequiresPreviewSelectionsForEveryRound(Difficulty difficulty) {
        GameConfiguration previous = storeConfiguration(1, OWNER, 0);
        var input = retainedInput(previous);
        input.difficulty = difficulty;
        input.rounds = List.of(previewRound(1), input.rounds.get(1));
        assertThrows(InvalidGameConfigurationException.class,
                () -> useCase.updateById(OWNER, 1, 0, input.command()));
        assertNoPreparationOrWrites();

        input.rounds = List.of(previewRound(1), previewRound(2), previewRound(3));
        GameConfiguration updated = useCase.updateById(OWNER, 1, 0, input.command());

        assertEquals(difficulty, updated.difficulty());
        assertEquals(List.of(100L, 101L, 102L), updated.rounds().stream().map(RoundConfiguration::problemId).toList());
        assertEquals(3, repository.problemAllocations);
        assertEquals(3, repository.lastProblems.size());
        assertTrue(repository.lastProblems.stream().allMatch(problem -> problem.problem().difficulty() == difficulty));
        assertEquals(1, repository.updates);
    }

    @Test
    void unchangedValueUpdatesStillIncrementRevisionExactlyOnce() {
        GameConfiguration previous = storeConfiguration(1, OWNER, 0);
        GameConfiguration updated = useCase.updateById(OWNER, 1, 0, retainedInput(previous).command());
        GameConfiguration updatedAgain = useCase.updateById(OWNER, 1, 1, retainedInput(updated).command());

        assertEquals(1, updated.revision());
        assertEquals(2, updatedAgain.revision());
        assertEquals(previous.rounds(), updatedAgain.rounds());
        assertEquals(previous.title(), updatedAgain.title());
        assertEquals(2, repository.updates);
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, Long.MIN_VALUE})
    void rejectsNegativeExpectedRevisionsBeforeReading(long revision) {
        assertThrows(InvalidGameConfigurationException.class,
                () -> useCase.updateById(OWNER, 1, revision, new Input().command()));
        assertEquals(0, repository.reads);
        assertNoPreparationOrWrites();
    }

    @Test
    void staleAndExhaustedRevisionsFailBeforeGenerationOrWrites() {
        storeConfiguration(1, OWNER, 2);
        storeConfiguration(2, OWNER, Long.MAX_VALUE);
        var mockedGenerator = mock(GraphGenerator.class);
        var application = new GameConfigurationUseCase(repository, mockedGenerator, clock);

        assertThrows(GameConfigurationConflictException.class,
                () -> application.updateById(OWNER, 1, 1, new Input().command()));
        assertThrows(GameConfigurationConflictException.class,
                () -> application.updateById(OWNER, 1, 3, new Input().command()));
        assertThrows(GameConfigurationConflictException.class,
                () -> application.updateById(OWNER, 2, Long.MAX_VALUE, new Input().command()));

        verifyNoInteractions(mockedGenerator);
        assertNoPreparationOrWrites();
    }

    @Test
    void acceptsTheLastRepresentableRevision() {
        GameConfiguration previous = storeConfiguration(1, OWNER, Long.MAX_VALUE - 1);

        GameConfiguration updated = useCase.updateById(OWNER, 1, Long.MAX_VALUE - 1, retainedInput(previous).command());

        assertEquals(Long.MAX_VALUE, updated.revision());
        assertEquals(1, repository.updates);
    }

    @Test
    void aConcurrentUpdateRejectionBecomesConflictWithoutFallbackWrites() {
        GameConfiguration previous = storeConfiguration(1, OWNER, 0);
        repository.rejectUpdate = true;

        assertThrows(GameConfigurationConflictException.class,
                () -> useCase.updateById(OWNER, 1, 0, new Input().command()));

        assertEquals(1, repository.updates);
        assertEquals(0, repository.creates);
        assertEquals(0, repository.expectedRevision);
        assertEquals(1, repository.lastConfiguration.revision());
        assertEquals(1, repository.lastProblems.size());
        assertEquals(0, repository.configurationAllocations);
        assertEquals(0, repository.problemAllocations);
        assertNull(repository.lastSaved);
        assertSame(previous, repository.configurations.get(1L));
        assertTrue(repository.problems.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(longs = {-7200, -1, 0, 1, 7200})
    void updateTimestampNeverMovesBackwardAndCreationTimeIsPreserved(long offset) {
        GameConfiguration previous = storeConfiguration(1, OWNER, 0);
        Instant clockTime = previous.updatedAt().plusSeconds(offset);
        var application = new GameConfigurationUseCase(repository, generator, Clock.fixed(clockTime, ZoneOffset.UTC));

        GameConfiguration updated = application.updateById(OWNER, 1, 0, retainedInput(previous).command());

        assertEquals(previous.createdAt(), updated.createdAt());
        assertEquals(offset > 0 ? clockTime : previous.updatedAt(), updated.updatedAt());
        assertEquals(1, updated.revision());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void generationFailuresPropagateUnchangedWithoutPartialWrites(boolean update) {
        GameConfiguration previous = storeConfiguration(1, OWNER, 0);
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
        assertEquals(0, repository.configurationAllocations);
        assertEquals(0, repository.problemAllocations);
        assertEquals(0, repository.creates);
        assertEquals(0, repository.updates);
        assertSame(previous, repository.configurations.get(1L));
        assertTrue(repository.problems.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void storageFailuresPropagateUnchangedWithExactlyOneWriteAttempt(boolean update) {
        GameConfiguration previous = storeConfiguration(1, OWNER, 0);
        var failure = new IllegalArgumentException("Storage failed");
        repository.writeFailure = failure;

        RuntimeException thrown = assertThrows(IllegalArgumentException.class, () -> {
            if (update) {
                useCase.updateById(OWNER, 1, 0, new Input().command());
            } else {
                useCase.create(OWNER, new Input().command());
            }
        });

        assertSame(failure, thrown);
        assertEquals(update ? 0 : 1, repository.creates);
        assertEquals(update ? 1 : 0, repository.updates);
        assertSame(previous, repository.configurations.get(1L));
        assertTrue(repository.problems.isEmpty());
    }

    private void assertNoPreparationOrWrites() {
        assertEquals(0, repository.configurationAllocations);
        assertEquals(0, repository.problemAllocations);
        assertEquals(0, repository.creates);
        assertEquals(0, repository.updates);
    }

    private GameConfiguration storeConfiguration(long id, long ownerId, long revision) {
        var configuration = new GameConfiguration(id, ownerId, "Game", null, Difficulty.EASY,
                GameMode.GUIDED, false, false, revision, NOW.minusSeconds(3600), NOW.minusSeconds(60),
                List.of(new RoundConfiguration(id, 1, 10, 7), new RoundConfiguration(id, 2, 11, 7),
                        new RoundConfiguration(id, 3, 12, 7)));
        repository.configurations.put(id, configuration);
        return configuration;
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

    /** Test-only adapter; database transaction guarantees still require future JPA integration tests. */
    private static final class RepositoryDouble implements GameConfigurationRepository {
        private final Map<Long, GameConfiguration> configurations = new LinkedHashMap<>();
        private final Map<Long, GeneratedProblem> problems = new LinkedHashMap<>();
        private long nextConfigurationId = 1;
        private long nextProblemId = 100;
        private int configurationAllocations;
        private int problemAllocations;
        private int reads;
        private long queriedId;
        private long queriedOwner;
        private List<GameConfiguration> lastReadList;
        private int creates;
        private int updates;
        private ConfigurationToSave lastConfiguration;
        private List<NewProblem> lastProblems;
        private GameConfiguration lastSaved;
        private long updatedId;
        private long expectedRevision;
        private boolean rejectUpdate;
        private RuntimeException writeFailure;

        @Override
        public Optional<GameConfiguration> findByIdAndOwnerId(long id, long ownerId) {
            reads++;
            queriedId = id;
            queriedOwner = ownerId;
            return Optional.ofNullable(configurations.get(id)).filter(configuration -> configuration.ownerId() == ownerId);
        }

        @Override
        public List<GameConfiguration> findAllByOwnerId(long ownerId) {
            reads++;
            queriedOwner = ownerId;
            lastReadList = new ArrayList<>(configurations.values().stream()
                    .filter(configuration -> configuration.ownerId() == ownerId).toList());
            return lastReadList;
        }

        @Override
        public GameConfiguration create(ConfigurationToSave configuration) {
            creates++;
            captureWrite(configuration);
            while (configurations.containsKey(nextConfigurationId)) {
                nextConfigurationId++;
            }
            configurationAllocations++;
            return commit(nextConfigurationId++, configuration);
        }

        @Override
        public Optional<GameConfiguration> updateIfRevisionMatches(
                long id, long expectedRevision, ConfigurationToSave configuration) {
            updates++;
            updatedId = id;
            this.expectedRevision = expectedRevision;
            captureWrite(configuration);
            GameConfiguration previous = configurations.get(id);
            if (rejectUpdate || previous == null || previous.ownerId() != configuration.ownerId()
                    || previous.revision() != expectedRevision) {
                return Optional.empty();
            }
            return Optional.of(commit(id, configuration));
        }

        private void captureWrite(ConfigurationToSave configuration) {
            lastConfiguration = configuration;
            lastProblems = configuration.rounds().stream()
                    .map(RoundToSave::problem)
                    .filter(NewProblem.class::isInstance)
                    .map(NewProblem.class::cast)
                    .toList();
            if (writeFailure != null) {
                throw writeFailure;
            }
        }

        private GameConfiguration commit(long id, ConfigurationToSave configuration) {
            var newProblems = new LinkedHashMap<Long, GeneratedProblem>();
            var rounds = new ArrayList<RoundConfiguration>();
            for (var round : configuration.rounds()) {
                long problemId = switch (round.problem()) {
                    case RetainedProblem retained -> retained.problemId();
                    case NewProblem generated -> {
                        problemAllocations++;
                        long assignedId = nextProblemId++;
                        newProblems.put(assignedId, generated.problem());
                        yield assignedId;
                    }
                };
                rounds.add(new RoundConfiguration(id, round.roundNumber(), problemId, round.timeLimitMinutes()));
            }
            lastSaved = new GameConfiguration(id, configuration.ownerId(), configuration.title(),
                    configuration.description(), configuration.difficulty(), configuration.mode(),
                    configuration.penaltiesEnabled(), configuration.spectatingEnabled(), configuration.revision(),
                    configuration.createdAt(), configuration.updatedAt(), rounds);
            configurations.put(id, lastSaved);
            problems.putAll(newProblems);
            return lastSaved;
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
