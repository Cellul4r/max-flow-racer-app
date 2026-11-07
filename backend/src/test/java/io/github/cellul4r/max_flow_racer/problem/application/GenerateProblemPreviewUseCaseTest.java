package io.github.cellul4r.max_flow_racer.problem.application;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GeneratedProblem;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GenerationProvenance;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GenerateProblemPreviewUseCaseTest {

    private final GraphGenerator generator = mock(GraphGenerator.class);
    private final GenerateProblemPreviewUseCase useCase = new GenerateProblemPreviewUseCase(generator);

    @Test
    void rejectsNullGenerator() {
        assertThrows(IllegalArgumentException.class, () -> new GenerateProblemPreviewUseCase(null));
    }

    @Test
    void rejectsNullDifficultyBeforeCallingGenerator() {
        assertThrows(IllegalArgumentException.class, () -> useCase.execute(null, 42));

        verifyNoInteractions(generator);
    }

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void mapsPreviewFromGeneratedResultForEveryDifficulty(Difficulty difficulty) {
        GeneratedProblem generated = new GraphGenerator().generate(difficulty, 42);
        GenerationProvenance original = generated.provenance();
        GenerationProvenance provenance = new GenerationProvenance(original.requestedSeed(),
                original.candidateSeed(), "test-generator-version", original.attempts(), original.fallback());
        GeneratedProblem supplied = new GeneratedProblem(generated.graph(), generated.difficulty(),
                generated.settings(), provenance, generated.referenceAnalysis(), generated.cancellationCertificate());
        when(generator.generate(difficulty, 42)).thenReturn(supplied);

        GenerateProblemPreviewUseCase.Result result = useCase.execute(difficulty, 42);

        assertAll(
                () -> assertSame(supplied.graph(), result.graph()),
                () -> assertEquals(supplied.difficulty(), result.difficulty()),
                () -> assertEquals(supplied.provenance().requestedSeed(), result.requestedSeed()),
                () -> assertEquals("test-generator-version", result.generatorVersion()));
        verify(generator).generate(difficulty, 42);
    }

    @ParameterizedTest
    @ValueSource(longs = {Long.MIN_VALUE, -1, 0, Long.MAX_VALUE})
    void forwardsTheEntireSignedSeedRangeWithoutChangingIt(long seed) {
        GeneratedProblem generated = new GraphGenerator().generate(Difficulty.EASY, seed);
        when(generator.generate(Difficulty.EASY, seed)).thenReturn(generated);

        GenerateProblemPreviewUseCase.Result result = useCase.execute(Difficulty.EASY, seed);

        assertEquals(seed, result.requestedSeed());
        verify(generator).generate(Difficulty.EASY, seed);
    }

    @Test
    void propagatesGeneratorFailureWithoutReturningAPreview() {
        IllegalStateException failure = new IllegalStateException("Invalid fallback catalog");
        when(generator.generate(Difficulty.HARD, 42)).thenThrow(failure);

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> useCase.execute(Difficulty.HARD, 42));

        assertSame(failure, thrown);
        verify(generator).generate(Difficulty.HARD, 42);
    }
}
