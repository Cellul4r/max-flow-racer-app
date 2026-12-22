package io.github.cellul4r.max_flow_racer.gameconfiguration.application;

import static io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.PreviewProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.RoundInput;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationFixtures.CountingClock;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationFixtures.Input;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.NewProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.RoundToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.CreateGameConfigurationGateway;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.InvalidGameConfigurationException;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GeneratedProblem;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;

class CreateGameConfigurationUseCaseTest {
    private final CreateGameConfigurationGateway gateway = mock(CreateGameConfigurationGateway.class);
    private final GraphGenerator generator = new GraphGenerator();
    private final CreateGameConfigurationUseCase useCase = useCase(generator, fixedClock());

    private CreateGameConfigurationUseCase useCase(GraphGenerator graphGenerator, Clock clock) {
        return new CreateGameConfigurationUseCase(gateway, new GameConfigurationCommandValidator(),
                new ConfigurationSnapshotFactory(graphGenerator), clock);
    }

    @ParameterizedTest
    @ValueSource(ints = { 1, 2, 3 })
    void createsCompleteSnapshotsAndReconstructsEveryPreviewInOneWrite(int roundCount) {
        stubCreate(gateway, 1, 100);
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

        GameConfiguration result = useCase.execute(OWNER, input.command());

        ConfigurationToSave saved = capturedCreate(gateway);
        List<NewProblem> problems = newProblems(saved);
        assertAll(
                () -> assertEquals(1, result.id()),
                () -> assertEquals(OWNER, result.ownerId()),
                () -> assertEquals(input.title, result.settings().title()),
                () -> assertEquals(input.description, result.settings().description()),
                () -> assertEquals(input.difficulty, result.settings().difficulty()),
                () -> assertEquals(GameMode.CHALLENGE, result.settings().mode()),
                () -> assertTrue(result.settings().penaltiesEnabled()),
                () -> assertTrue(result.settings().spectatingEnabled()),
                () -> assertEquals(0, result.revision()),
                () -> assertEquals(NOW, result.createdAt()),
                () -> assertEquals(NOW, result.updatedAt()),
                () -> assertEquals(roundCount, problems.size()));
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
        when(gateway.create(any())).thenReturn(adapterResult);

        GameConfiguration saved = useCase.execute(OWNER, new Input().command());

        assertSame(adapterResult, saved);
        assertInstanceOf(NewProblem.class, capturedCreate(gateway).rounds().getFirst().problem());
    }

    @ParameterizedTest
    @ValueSource(longs = { Long.MIN_VALUE, -1, 0, Long.MAX_VALUE })
    void acceptsFullSignedSeedRangeAndCustomPositiveMinutes(long seed) {
        stubCreate(gateway, 1, 100);
        var input = new Input();
        input.rounds = List.of(previewRound(1, RoundSchedule.MAX_TIME_LIMIT_MINUTES, seed));

        GameConfiguration result = useCase.execute(Long.MAX_VALUE, input.command());

        assertEquals(Long.MAX_VALUE, result.ownerId());
        assertEquals(RoundSchedule.MAX_TIME_LIMIT_MINUTES, result.rounds().getFirst().timeLimitMinutes());
        assertEquals(seed, newProblems(capturedCreate(gateway)).getFirst().problem().provenance().requestedSeed());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "   ", "Description" })
    void preservesOptionalDescriptions(String description) {
        stubCreate(gateway, 1, 100);
        var input = new Input();
        input.description = description;

        assertEquals(description, useCase.execute(OWNER, input.command()).settings().description());
    }

    @Test
    void readsClockExactlyOnce() {
        stubCreate(gateway, 1, 100);
        var countingClock = new CountingClock();

        GameConfiguration created = useCase(generator, countingClock).execute(OWNER, new Input().command());

        assertEquals(1, countingClock.reads);
        assertEquals(created.createdAt(), created.updatedAt());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource(INVALID_COMMANDS)
    void rejectsMalformedCommandsWithoutWrites(String name, Consumer<Input> change) {
        var input = new Input();
        change.accept(input);

        assertThrows(InvalidGameConfigurationException.class, () -> useCase.execute(OWNER, input.command()));

        verifyNoInteractions(gateway);
    }

    @Test
    void rejectsNullCommandsAndDependencies() {
        var validator = new GameConfigurationCommandValidator();
        var snapshots = new ConfigurationSnapshotFactory(generator);
        var clock = fixedClock();

        assertThrows(InvalidGameConfigurationException.class, () -> useCase.execute(OWNER, null));
        assertThrows(IllegalArgumentException.class,
                () -> new CreateGameConfigurationUseCase(null, validator, snapshots, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new CreateGameConfigurationUseCase(gateway, null, snapshots, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new CreateGameConfigurationUseCase(gateway, validator, null, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new CreateGameConfigurationUseCase(gateway, validator, snapshots, null));
        assertThrows(IllegalArgumentException.class, () -> new ConfigurationSnapshotFactory(null));
        verifyNoInteractions(gateway);
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1, Long.MIN_VALUE })
    void rejectsInvalidOwnerIdsBeforeAccessingTheGateway(long invalidId) {
        assertThrows(InvalidGameConfigurationException.class,
                () -> useCase.execute(invalidId, new Input().command()));
        verifyNoInteractions(gateway);
    }

    @Test
    void rejectsEvenAnExistingProblemBelongingToTheOwner() {
        var existing = configuration(1, OWNER, 0);

        var thrown = assertThrows(InvalidGameConfigurationException.class,
                () -> useCase.execute(OWNER, retainedInput(existing).command()));

        assertNeedsNewProblem(thrown, 0);
        verifyNoInteractions(gateway);
    }

    @Test
    void asksForANewProblemWhenARoundWasGeneratedByAnotherGeneratorVersion() {
        var input = new Input();
        input.rounds = List.of(previewRound(1), new RoundInput(2, 7, new PreviewProblem(42, "dag-v0")));

        var thrown = assertThrows(InvalidGameConfigurationException.class, () -> useCase.execute(OWNER, input.command()));

        assertNeedsNewProblem(thrown, 1);
        verifyNoInteractions(gateway);
    }

    @Test
    void generationFailuresPropagateUnchangedWithoutWrites() {
        // A test double is needed here: no valid input makes the real generator fail.
        var mockedGenerator = mock(GraphGenerator.class);
        var input = new Input();
        input.rounds = List.of(previewRound(1, 7, 1), previewRound(2, 7, 2));
        when(mockedGenerator.generate(Difficulty.EASY, 1)).thenReturn(generator.generate(Difficulty.EASY, 1));
        var failure = new IllegalArgumentException("Generator failed on second round");
        when(mockedGenerator.generate(Difficulty.EASY, 2)).thenThrow(failure);

        RuntimeException thrown = assertThrows(IllegalArgumentException.class,
                () -> useCase(mockedGenerator, fixedClock()).execute(OWNER, input.command()));

        assertSame(failure, thrown);
        verifyNoInteractions(gateway);
    }

    @Test
    void storageFailuresPropagateUnchangedWithExactlyOneWriteAttempt() {
        var failure = new IllegalArgumentException("Storage failed");
        when(gateway.create(any())).thenThrow(failure);

        RuntimeException thrown = assertThrows(IllegalArgumentException.class,
                () -> useCase.execute(OWNER, new Input().command()));

        assertSame(failure, thrown);
        verify(gateway, times(1)).create(any());
    }
}
