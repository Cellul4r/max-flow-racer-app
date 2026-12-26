package io.github.cellul4r.max_flow_racer.problem.application;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.GeneratedProblem;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GenerateProblemPreviewUseCaseTest {

    private static final long SEED = 42;

    private final GraphGenerator generator = new GraphGenerator();
    private final GenerateProblemPreviewUseCase useCase =
            new GenerateProblemPreviewUseCase(generator, new ProblemSeedGenerator(() -> SEED));

    @Test
    void rejectsNullGenerator() {
        assertThrows(IllegalArgumentException.class,
                () -> new GenerateProblemPreviewUseCase(null, new ProblemSeedGenerator(() -> SEED)));
    }

    @Test
    void rejectsNullSeedGenerator() {
        assertThrows(IllegalArgumentException.class, () -> new GenerateProblemPreviewUseCase(generator, null));
    }

    @Test
    void rejectsNullDifficulty() {
        assertThrows(IllegalArgumentException.class, () -> useCase.execute(null));
    }

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void mapsPreviewFromGeneratedResultForEveryDifficulty(Difficulty difficulty) {
        GeneratedProblem expected = new GraphGenerator().generate(difficulty, SEED);

        GenerateProblemPreviewUseCase.Result result = useCase.execute(difficulty);

        assertAll(
                () -> assertEquals(expected.graph(), result.graph()),
                () -> assertEquals(difficulty, result.difficulty()),
                () -> assertEquals(SEED, result.requestedSeed()),
                () -> assertEquals(GraphGenerator.VERSION, result.generatorVersion()));
    }

    @ParameterizedTest
    @ValueSource(longs = {Long.MIN_VALUE, -1, 0, Long.MAX_VALUE})
    void forwardsTheDrawnSeedAcrossTheEntireSignedRangeWithoutChangingIt(long seed) {
        var seededUseCase = new GenerateProblemPreviewUseCase(generator, new ProblemSeedGenerator(() -> seed));

        GenerateProblemPreviewUseCase.Result result = seededUseCase.execute(Difficulty.EASY);

        assertEquals(seed, result.requestedSeed());
        assertEquals(new GraphGenerator().generate(Difficulty.EASY, seed).graph(), result.graph());
    }

    @Test
    void propagatesGeneratorFailureWithoutReturningAPreview() {
        // A test double is needed here: no valid input makes the real generator fail.
        GraphGenerator failingGenerator = mock(GraphGenerator.class);
        IllegalStateException failure = new IllegalStateException("Invalid fallback catalog");
        when(failingGenerator.generate(Difficulty.HARD, SEED)).thenThrow(failure);
        var failingUseCase = new GenerateProblemPreviewUseCase(failingGenerator, new ProblemSeedGenerator(() -> SEED));

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> failingUseCase.execute(Difficulty.HARD));

        assertSame(failure, thrown);
    }
}
